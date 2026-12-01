// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Preference repository: DataStore Preferences is the single source of truth,
 * with a one-time `SharedPreferences` `"matrix"` upgrade path preserving every
 * key/value.
 *
 * - The DataStore delegate below declares a [SharedPreferencesMigration] for
 *   the same `"matrix"` name, so the first DataStore access on an upgraded
 *   install copies every legacy key/value into DataStore exactly once
 *   (covered by `DataStoreMigrationTest`, which runs the real migration
 *   against a seeded legacy store). Fresh installs simply start empty.
 * - The wallpaper engine needs synchronous reads, so [startup] performs ONE
 *   blocking `data.first()` (engine `onCreate`, Settings `onCreate` — the
 *   second call is a no-op) and snapshots every key into an in-memory map.
 *   All synchronous readers ([getBoolean]/[getInt]/[getString]/[snapshot])
 *   read that map; all writers update DataStore (async, IO thread) AND the
 *   snapshot synchronously, so readers never see stale values.
 * - Writers update the in-memory snapshot synchronously, then hand the
 *   operation to a single ordered [PrefWriteQueue], so a burst of writes
 *   (slider drag) can never persist an earlier value last. A failed disk
 *   write is logged, never silent.
 * - [addOnChangeListener] replaces the old `OnSharedPreferenceChangeListener`
 *   wiring: listeners are notified synchronously on the calling thread with
 *   the changed key, and the snapshot is already updated when they run.
 * - [migratableEntries] is the pure-JVM model of the preserve-everything
 *   rule (same supported-type filter the real migration applies), covered by
 *   `PrefsLogicTest`.
 */
private const val STORE_NAME = "matrix"

private const val TAG = "GhostRain"

val Context.matrixDataStore by preferencesDataStore(
        name = STORE_NAME,
        produceMigrations = { ctx -> listOf(SharedPreferencesMigration(ctx, STORE_NAME)) }
)

object MatrixDataStore {

    /**
     * Pure-JVM model of the migration rule: keep every entry whose runtime
     * type DataStore Preferences supports (Boolean, Int, Long, Float,
     * String, Set<String>), preserving keys and values verbatim. Anything
     * else (impossible from `SharedPreferences.getAll` in practice, which
     * only holds those types) is dropped rather than crashing the
     * migration.
     */
    fun migratableEntries(all: Map<String, *>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in all) {
            when (v) {
                is Boolean, is Int, is Long, is Float, is String -> out[k] = v
                is Set<*> ->
                    if (v.all { it is String }) {
                        @Suppress("UNCHECKED_CAST")
                        out[k] = (v as Set<String>).toSet()
                    }
                else -> Unit // unsupported type: skip, never fail migration
            }
        }
        return out
    }

    private val lock = Any()
    private val snapshot = LinkedHashMap<String, Any?>()
    @Volatile private var started = false
    private var appCtx: Context? = null
    private val listeners = CopyOnWriteArrayList<(String?) -> Unit>()
    private val io: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    /**
     * Load DataStore (running the one-time legacy migration on upgrade) and
     * snapshot every key for synchronous readers. Blocks the caller once;
     * later calls return immediately. Must precede any read/write.
     */
    fun startup(context: Context) {
        synchronized(lock) { if (started) return }
        val app = context.applicationContext
        val data = try {
            runBlocking { app.matrixDataStore.data.first() }
        } catch (_: Exception) {
            emptyPreferences()
        }
        synchronized(lock) {
            if (!started) {
                appCtx = app
                snapshot.clear()
                for ((k, v) in data.asMap()) snapshot[k.name] = v
                started = true
            }
        }
    }

    /** Defensive copy of the snapshot (e.g. for [RainSettings]). */
    fun snapshot(): Map<String, Any?> = synchronized(lock) { snapshot.toMap() }

    fun getBoolean(key: String, def: Boolean): Boolean =
            synchronized(lock) { snapshot[key] as? Boolean ?: def }

    fun getInt(key: String, def: Int): Int =
            synchronized(lock) { snapshot[key] as? Int ?: def }

    fun getFloat(key: String, def: Float): Float =
            synchronized(lock) { snapshot[key] as? Float ?: def }

    fun getString(key: String, def: String?): String? =
            synchronized(lock) { snapshot[key] as? String ?: def }

    /**
     * Change listener; invoked synchronously on the writer's thread with the
     * changed key (`null` after a batched write). Unregister with
     * [removeOnChangeListener] when the owner is destroyed.
     */
    fun addOnChangeListener(l: (String?) -> Unit) {
        listeners.add(l)
    }

    fun removeOnChangeListener(l: (String?) -> Unit) {
        listeners.remove(l)
    }

    private fun store() = checkNotNull(appCtx) {
        "MatrixDataStore.startup() must be called before any write"
    }.matrixDataStore

    /** One write operation; the queue applies operations in submit order. */
    internal sealed interface WriteOp {
        data class Put(val key: String, val value: Any) : WriteOp
        data class Batch(val entries: List<Pair<String, Any>>) : WriteOp
    }

    private val writes: PrefWriteQueue<WriteOp> by lazy {
        PrefWriteQueue(io) { op -> applyWrite(op) }
    }

    /**
     * Apply one queued write. A failure is logged instead of dropped: the
     * in-memory snapshot stays authoritative for this session either way, so
     * the only visible effect is that the value does not survive a restart.
     */
    private suspend fun applyWrite(op: WriteOp) {
        when (op) {
            is WriteOp.Put -> try {
                store().edit { prefs -> applyPref(prefs, op.key, op.value) }
            } catch (e: Exception) {
                Log.e(TAG, "pref write failed: ${op.key}", e)
            }
            is WriteOp.Batch -> try {
                store().edit { prefs ->
                    for ((key, value) in op.entries) applyPref(prefs, key, value)
                }
            } catch (e: Exception) {
                Log.e(TAG, "pref batch write failed", e)
            }
        }
    }

    private fun applyPref(prefs: MutablePreferences, key: String, value: Any) {
        when (value) {
            is Boolean -> prefs[booleanPreferencesKey(key)] = value
            is Int -> prefs[intPreferencesKey(key)] = value
            is Long -> prefs[longPreferencesKey(key)] = value
            is Float -> prefs[floatPreferencesKey(key)] = value
            is String -> prefs[stringPreferencesKey(key)] = value
            else -> error("unsupported pref type for $key")
        }
    }

    fun putBoolean(key: String, value: Boolean) {
        synchronized(lock) { snapshot[key] = value }
        notifyChanged(key)
        writes.submit(WriteOp.Put(key, value))
    }

    fun putInt(key: String, value: Int) {
        synchronized(lock) { snapshot[key] = value }
        notifyChanged(key)
        writes.submit(WriteOp.Put(key, value))
    }

    fun putFloat(key: String, value: Float) {
        synchronized(lock) { snapshot[key] = value }
        notifyChanged(key)
        writes.submit(WriteOp.Put(key, value))
    }

    fun putString(key: String, value: String) {
        synchronized(lock) { snapshot[key] = value }
        notifyChanged(key)
        writes.submit(WriteOp.Put(key, value))
    }

    /**
     * Apply a group of writes as one queue entry and one listener callback.
     * Used by reset/undo so a burst does not cause a disk transaction and a
     * recomposition per key.
     */
    fun putAll(entries: Map<String, Any>) {
        if (entries.isEmpty()) return
        synchronized(lock) {
            for ((key, value) in entries) snapshot[key] = value
        }
        notifyChanged(null)
        writes.submit(WriteOp.Batch(entries.toList()))
    }

    private fun notifyChanged(key: String?) {
        for (l in listeners) {
            try {
                l(key)
            } catch (e: Exception) {
                Log.w(TAG, "pref change listener failed", e)
            }
        }
    }
}
