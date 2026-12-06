# PyForge

**A pocket Python workstation for Android.** Native Material 3 shell, embedded
CPython, an offline CodeMirror editor, a real file browser, package management,
and a viewer for whatever you throw at it.

No account. No telemetry. No terminal needed. Network is touched only when you
ask PyPI for a package.

<p align="center">
  <img src="android/app/src/main/res/drawable/ic_launcher.xml" width="110" alt="PyForge mark" />
</p>

## What it does

| Area | Capability |
| --- | --- |
| **Editor** | CodeMirror 5 piped into a native WebView. Python/JS/JSON/Markdown/HTML/CSS syntax highlighting, bracket matching, auto-close, folding, line numbers, word wrap, search, undo/redo, autosave, and a mobile key strip (Tab, brackets, quotes, arrows, indent). |
| **Runner** | Real CPython 3.12 through [Chaquopy](https://chaquo.com/chaquopy/) (MIT). Runs scripts in a background thread, streams stdout/stderr, converts `input()` into a native dialog, supports `sys.argv`, working-directory imports, and stop/interrupt. |
| **Console** | Persistent REPL namespace. Expressions echo their repr; statements run like a script. Same output panel as the runner. |
| **Files** | App-private workspace with create/rename/delete/import. Browse device folders through Android's Storage Access Framework — no broad storage permission. |
| **Viewer** | Images with pinch-zoom, PDFs rendered page-by-page with `PdfRenderer`, text with line numbers, binary hex preview, share/open-with. |
| **Packages** | Lists bundled and user-installed packages. Looks up PyPI, resolves dependencies, verifies SHA-256, installs pure-Python wheels into a private `site-packages`, and uninstalls cleanly. |
| **Offline** | Everything except PyPI lookups works with the radio off. Wheels are cached for offline reinstall. |

## Why Chaquopy instead of Kivy/Buildozer?

Kivy is excellent for Python-first apps, but this app is mostly *Android
integration*: SAF, IME, PDF rendering, image decoding, and lifecycle. Those are
native capabilities that would still need Java bridges under Kivy, while the
Buildozer/p4a toolchain makes CI builds much slower. Chaquopy embeds CPython as
a library and lets the shell be normal Kotlin/Compose, so the app behaves like a
native editor.

## Architecture

```
android/app/src/main/
├── java/com/abinashgogoi/pyforge/
│   ├── MainActivity.kt              # edge-to-edge Compose host
│   ├── PyForgeApp.kt                # PyApplication + workspace bootstrap
│   ├── core/                        # Workspace, SAF, prefs, models
│   ├── py/
│   │   ├── PyRuntime.kt             # Chaquopy engine, one job at a time
│   │   ├── PyBridge.kt              # stdout/stderr/input/stop bridge
│   │   └── PipManager.kt            # JSON bridge to the wheel installer
│   └── ui/                          # Compose screens, editor WebView, dialogs
├── python/
│   ├── pyforge_runner.py            # script + REPL execution, interruption
│   └── pyforge_pip.py               # resolver, downloader, extractor
└── assets/
    ├── editor/                      # vendored CodeMirror 5.65.18 + glue
    └── samples/                     # starter workspace, copied on first run
```

### Execution model

`PyRuntime` starts one daemon thread per run. Kotlin passes a `PyBridge`
object into Python; the runner swaps `sys.stdout`, `sys.stderr`, `sys.stdin`,
and `builtins.input`, then compiles the file with its real path so tracebacks
are accurate. Output is batched for ~40 ms to keep recomposition cheap.

`Stop` sets a flag and raises `KeyboardInterrupt` asynchronously in the Python
thread. A trace hook is installed as a fallback on platforms without `ctypes`.
If the script is blocked in `input()`, cancel unblocks it with `EOFError`.

### Package manager

`pyforge_pip.py` is a deliberately small pip:

1. Query `https://pypi.org/pypi/<name>/json`.
2. Pick the highest release with a `*-none-any.whl` compatible with Python 3.12.
3. Walk `Requires-Dist`, honouring environment/extra markers.
4. Download to a cache, verify SHA-256, and unzip into
   `files/python-site` (zip-slip guarded).
5. `sys.path` is prepended with that folder on every run.

Native wheels are intentionally **not** built at runtime: there is no compiler
or NDK on the device. The base APK bundles the common ones (`numpy`, `pillow`,
`requests`, `pyyaml`, …). Heavy options such as **pandas** are published as
prebuilt Android wheels in GitHub Releases and installed on demand from
**Packages ▸ Installed ▸ Optional ML extras**; the download is SHA-256 checked
and unpacked into the same private `site-packages` folder.

## Build with GitHub Actions (recommended)

Every push to `main` builds a **signed release APK** and uploads it as an
artifact (`pyforge-apk-<version>`):

```bash
gh run list --limit 1
gh run watch
gh run download --name pyforge-apk-<version>
```

Tag a release to attach signed APKs to a GitHub Release:

```bash
git tag v0.1.0
git push origin v0.1.0
```

The workflow sets up JDK 17, host Python 3.12 (required by Chaquopy for `.pyc`
compilation and wheel resolution), Gradle caching, and optionally signs a
release build.

### Signed releases

The workflow **always builds a signed release APK**, never a debug one.

- If the repository secrets below exist, that permanent key is used.
- Otherwise the workflow generates a fresh 4096-bit RSA key, signs the release
  with it, and uploads the key as the artifact
  `pyforge-signing-key-DO-NOT-SHARE` together with its passwords.

The key matters: Android refuses to install an update signed by a different
key. For repeatable updates, download that artifact once and store it:

```bash
unzip pyforge-signing-key-DO-NOT-SHARE.zip
base64 -w0 release.jks > keystore.b64
gh secret set KEYSTORE_BASE64 < keystore.b64
gh secret set KEYSTORE_PASSWORD --body '<storePassword from credentials.txt>'
gh secret set KEY_ALIAS --body '<keyAlias from credentials.txt>'
gh secret set KEY_PASSWORD --body '<keyPassword from credentials.txt>'
```

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | `base64 -w0 release.jks` |
| `KEYSTORE_PASSWORD` | keystore password |
| `KEY_ALIAS` | key alias |
| `KEY_PASSWORD` | key password |

Back up `release.jks`; losing it permanently breaks updates. Never commit it.


## Build locally

Requires JDK 17, Android SDK 35, and Python 3.12 on `PATH`.

```bash
cd android
./gradlew assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

## Add a native package

Edit `android/app/build.gradle.kts`:

```kotlin
chaquopy {
    defaultConfig {
        pip {
            install("pandas")   // must have a Chaquopy Android wheel
        }
    }
}
```

Rebuild. Verify the package appears under **Packages ▸ Built into the app**.

## Limits worth knowing

- `minSdk 24` (Android 7), `targetSdk 35`, `arm64-v8a` + `x86_64` only
  (Python 3.12 dropped 32-bit ABIs).
- `multiprocessing` is largely unavailable on Android; use `multiprocessing.dummy`
  or threads.
- There is no terminal emulator, `pip` binary, or native compiler on-device.
- Runtime PyPI installs are pure-Python only; native choices come from the
  curated **ML extras** catalog (prebuilt, hash-verified).
- Files in the workspace are app-private. Use import/export or the device
  browser to move them.
- The editor loads CodeMirror in a WebView. Very large files (>4 MB) open
  read-only in the text viewer instead.

## License

MIT. Chaquopy is MIT. CodeMirror is MIT.
