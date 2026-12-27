"""Build the offline Japanese display annotations. Run from the repo root.

gh release download -R Doublevil/JmdictFurigana '2.3.1+2026-12-25' -p JmdictFurigana.json.zip
gh release download -R scriptin/jmdict-simplified '3.6.2+20261221203755' -p 'kanjidic2-en*.json.zip'
python3 scripts/letter-readings.py JmdictFurigana.json.zip kanjidic2-en*.json.zip

See app/src/main/assets/licenses/letter-readings.txt for data credits.
"""
import gzip
import json
import sys
from pathlib import Path
from zipfile import ZipFile


def load(path):
    with ZipFile(path) as archive:
        return json.loads(archive.read(archive.namelist()[0]).decode("utf-8-sig"))


def rows(furigana, kanjidic):
    for c in load(kanjidic)["characters"]:
        groups = (c.get("readingMeaning") or {}).get("groups", [])
        gloss = next((m["value"] for g in groups for m in g["meanings"] if m["lang"] == "en"), "")
        if gloss:
            yield [c["literal"], gloss]
    for entry in load(furigana):
        runs = entry["furigana"]
        # The core already handles single kanji and bare kana.
        if sum(bool(r.get("rt")) for r in runs) < 2:
            continue
        if "".join(r["ruby"] for r in runs) != entry["text"]:
            continue
        if "".join(r.get("rt") or r["ruby"] for r in runs) != entry["reading"]:
            continue
        yield [entry["text"], entry["reading"], *(s for r in runs for s in (r["ruby"], r.get("rt", "")))]


if __name__ == "__main__":
    dest = Path("app/src/main/assets/letter-readings.tsv.gz")
    with gzip.GzipFile(filename=str(dest), mode="wb", mtime=0) as out:
        for fields in rows(*sys.argv[1:]):
            assert all("\t" not in s and "\n" not in s for s in fields)
            out.write(("\t".join(fields) + "\n").encode())
