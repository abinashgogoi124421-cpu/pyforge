# PyForge workspace

This folder is yours. It lives in the app's private storage, so it survives
updates and needs no storage permission.

## What to try

1. Open `hello.py` and tap ▶. Type a name when the native input dialog appears.
2. Run `tour.py` for a quick look at the interpreter, files, and bundled packages.
3. Run `analyze.py` to read `data/students.csv` and write `report.txt`.
4. Run `image_demo.py` to generate `picture.png` with Pillow, then open it from Files.
5. Run `ml_starter.py` for an end-to-end ML demo: pandas data loading, a numpy
   neural network, accuracy metrics, and a matplotlib training curve.
6. Type Python directly into the console: tap `>>>` in the output panel.

## Rules of thumb

- Relative paths resolve from the folder of the file you run.
- `HOME` points at the app's private home directory.
- Anything you create stays on this device. There is no sync, account, or cloud.
- To bring in a file from Downloads, use **Files ▸ Import file**, or add a
  device folder through Android's own picker (read-only preview).

## Packages

Open the **Packages** tab to install pure-Python wheels from PyPI. Native
packages (`numpy`, `pillow`, `pyyaml`, …) are compiled into the APK at build
time; see `android/app/build.gradle.kts` if you maintain a fork.

Heavy machine-learning packages with native code (`pandas`, …) are kept out of
the base APK so it stays small. Install them once from
**Packages ▸ Installed ▸ Optional ML extras**; they are downloaded as prebuilt
Android wheels and unpacked into the app's private site-packages. Then run
`ml_starter.py` for an end-to-end data + neural-network demo.

Happy hacking.
