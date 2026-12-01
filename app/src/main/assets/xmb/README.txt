XMB wave wallpaper assets
=========================

Source: https://github.com/linkev/PlayStation-3-XMB
Pinned commit: 1ec453a9dddec5448d615116ff428349f42d454e
Upstream folder: ps3xmbwave/
License: MIT (see LICENSE-MIT.txt)

The JavaScript and CSS files in this directory are byte-identical copies of
the upstream files at the pinned commit. Only index.html was modified, for
use as an Android live wallpaper WebGL renderer:

1. Removed both window.createSettingsPanel({...}) calls and the developer
   controls they displayed.
2. Exposed window.xmbWebGL2 right after the WebGL2 context request, so the
   Android side can detect a missing WebGL2 context before the early return.
3. Added the window.setPaused, window.setPreset, and window.setSpeed bridge
   functions inside the renderer closure, next to the animation frame loop.
4. Set window.xmbReady once both the spline and particle layers are created.

All other rendering code is unchanged.
