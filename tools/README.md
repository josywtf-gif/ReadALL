# Reading fonts

CI prepares the offline catalog from the pinned Google Fonts revision with the included OFL licenses. For a local Android build, run from the project root:

```sh
python3 -m venv .venv
. .venv/bin/activate
pip install fonttools==4.59.0
python tools/prepare_reader_fonts.py
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

The script verifies the actual Cyrillic cmap for Russian, Ukrainian, Belarusian, Serbian and Macedonian letters (Bulgarian is covered by the same set), and refuses to produce fewer than 50 families. Other Cyrillic alphabets are not guaranteed. Original font files and their licenses are packaged as assets; the app never downloads fonts while reading.
