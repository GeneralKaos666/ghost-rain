// SPDX-License-Identifier: GPL-3.0-or-later
package org.ghostrain

/** App-level pref keys that drive the update prompt, not rain or HUD config. */
object AppPrefs {
    const val LAST_APPLIED_VERSION = "lastAppliedVersion"
    const val UPDATE_PROMPT_DISMISSED = "updatePromptDismissed"
    const val PENDING_PICKER_ENGINE = "pendingPickerEngine"

    const val ENGINE_RAIN = "rain"
    const val ENGINE_XMB = "xmb"
}
