#!/usr/bin/env python3
"""Build a reproducible offline catalog from a pinned Google Fonts revision."""
import concurrent.futures
import io
import pathlib
import re
import time
import urllib.parse
import urllib.request
from fontTools.ttLib import TTFont

REV = "92345ac0dbb28d27dbd32f3a782e84c55eaac214"
BASE = "https://raw.githubusercontent.com/google/fonts/" + REV + "/ofl/"
ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/assets/reader_fonts"
# Mix readable serif, sans, monospaced and decorative families, with reserves.
FAMILIES = """
notoserif literata lora merriweather ptserif alegreya vollkorn
bitter spectral sourceserif4 ebgaramond brygada1918 oldstandardtt
prata forum kurale cormorantgaramond ibmplexserif
notosans roboto opensans ptsans golostext inter manrope montserrat
rubik sourcesans3 firasans ibmplexsans andika nunito nunitosans
mulish onest arimo tinos raleway exo2 play comfortaa philosopher
notosansmono ptmono firamono ibmplexmono sourcecodepro cousine
caveat badscript yesevaone oswald
geologica commissioner overpass arsenal podkova jura sofiasans
sofiasanscondensed adventpro alumnisans unbounded robotocondensed
firasanscondensed firasansextracondensed cormorant cormorantinfant
cormorantsc ptserifcaption ptsanscaption ptsansnarrow marmelad
yanonekaffeesatz alegreyasans spectralsc neucha marckscript
""".split()
# All Russian, Ukrainian, Belarusian, Serbian and Macedonian letters (both cases).
# Bulgarian uses letters already in this set. Extended historical Cyrillic
# and all minority-language alphabets are not asserted to be universal.
LOWER = "абвгдеёжзийклмнопрстуфхцчшщъыьэюяґєіїўђјљњћџѓќѕ"
REQUIRED = set(map(ord, LOWER + LOWER.upper()))

def get(path):
    url = BASE + urllib.parse.quote(path, safe="/")
    for retry in range(4):
        try:
            with urllib.request.urlopen(url, timeout=40) as response:
                return response.read()
        except Exception:
            if retry == 3:
                raise
            time.sleep(2 ** retry)

def prepare(family):
    try:
        meta = get(family + "/METADATA.pb").decode("utf-8")
        if not re.search(r'^license: "OFL"', meta, re.M):
            return None
        name = re.search(r'^name: "([^"]+)"', meta, re.M).group(1)
        files = re.findall(r'filename: "([^"]+\.ttf)"', meta)
        regular = next((f for f in files if f.lower().endswith("regular.ttf")), None)
        variable = next((f for f in files if "[" in f and "italic" not in f.lower()), None)
        filename = regular or variable or next(f for f in files if "italic" not in f.lower())
        data = get(family + "/" + filename)
        with TTFont(io.BytesIO(data), lazy=True) as font:
            cmap = font.getBestCmap() or {}
            missing = REQUIRED - set(cmap)
            if missing:
                print("Skipping", name, "missing:", "".join(map(chr, sorted(missing))), flush=True)
                return None
        license_data = get(family + "/OFL.txt")
        if b"SIL OPEN FONT LICENSE" not in license_data.upper():
            raise ValueError("Missing OFL license")
        return family, name, data, license_data
    except Exception as exc:
        print("Skipping", family, str(exc), flush=True)
        return None

def main():
    OUT.mkdir(parents=True, exist_ok=True)
    # Fetch candidates in batches, stopping as soon as 50 verified families exist.
    selected = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        for i in range(0, len(FAMILIES), 8):
            selected.extend(item for item in pool.map(prepare, FAMILIES[i:i+8]) if item)
            if len(selected) >= 50:
                break
    if len(selected) < 50:
        raise RuntimeError(f"Only {len(selected)} verified font families; need 50")
    selected = selected[:50]
    for old in OUT.iterdir():
        if old.is_file():
            old.unlink()
    catalog = []
    for family, name, data, license_data in sorted(selected, key=lambda x:x[1].casefold()):
        (OUT / (family + ".ttf")).write_bytes(data)
        (OUT / (family + ".OFL.txt")).write_bytes(license_data)
        catalog.append(f"{family}\t{name}")
    (OUT / "catalog.tsv").write_text("\n".join(catalog) + "\n", encoding="utf-8")
    print("Verified", len(catalog), "offline Cyrillic fonts:", ", ".join(x.split("\t")[1] for x in catalog))

if __name__ == "__main__":
    main()
