# ZAYON Burik GLES layer (experimental)

This module implements an Android GLES layer that intercepts texture filtering calls:
- `retro`: nearest magnification and nearest mip selection.
- `smooth`: linear magnification and trilinear minification.
- any other property value: pass-through (does not change the game's requested values).

The mode is read from Android system property `debug.zayon.burik.mode`.

## Important Android restriction

Building/packaging this library does **not** grant permission to inject it into arbitrary games. Android's GLES loader only permits loading layers for debuggable target apps unless the device has root/userdebug access (or the target app explicitly opts in). A stock, non-root Redmi Note 13 cannot force this layer into a non-debuggable third-party game through Shizuku. The UI/integration must report this restriction rather than claiming success.

This is an original implementation; it does not include or reuse Vyron binaries or source.
