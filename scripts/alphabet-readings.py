"""Build offline display annotations from English Wiktionary via kaikki.org.

for lang in Arabic Hindi; do
  curl -fLSs "https://kaikki.org/dictionary/$lang/kaikki.org-dictionary-$lang.jsonl.gz" -o "$lang.jsonl.gz"
done
python3 scripts/alphabet-readings.py Arabic.jsonl.gz Hindi.jsonl.gz

See app/src/main/assets/licenses/alphabet-readings.txt for credits.
"""
import gzip
import json
from pathlib import Path
import re
import sys
from unicodedata import normalize


def annotations(source, lang):
    script = re.compile("[ء-غف-ي]" if lang == "ar" else "[ऄ-ह]")
    vowels = re.compile("[\u064b-\u0652\u0670]")
    entries = {}
    with gzip.open(source, "rt", encoding="utf-8") as lines:
        for row in lines:
            if '"romanization"' not in row:
                continue
            item = json.loads(row)
            word = normalize("NFC", item["word"])
            if item["lang_code"] != lang or not script.search(word):
                continue
            forms = item.get("forms", [])
            latin = next((f["form"] for f in forms if f.get("tags") == ["romanization"]), "")
            if not latin or not latin[0].isalpha() or script.search(latin) or (len(latin) == 1 and len(word) > 1):
                continue
            shown = word
            if lang == "ar":
                # Add vowel signs only when the underlying spelling is identical.
                marked = next((f["form"] for f in forms if "canonical" in f.get("tags", [])), word)
                marked = normalize("NFC", marked)
                if vowels.sub("", marked) == word:
                    shown = marked
            if any(c in word + shown + latin for c in "\r\n\t"):
                continue
            # Keep the first dictionary reading for the unmarked spelling,
            # and respect an exact vocalized form when one was saved.
            entries.setdefault(word, (shown, latin))
            entries.setdefault(shown, (shown, latin))
    return entries


if __name__ == "__main__":
    for lang, source in zip(("ar", "hi"), sys.argv[1:], strict=True):
        dest = Path(f"app/src/main/assets/alphabet-{lang}.tsv.gz")
        entries = annotations(source, lang)
        with gzip.GzipFile(filename=str(dest), mode="wb", mtime=0) as output:
            for key, (shown, latin) in sorted(entries.items()):
                output.write(f"{key}\t{shown if shown != key else ''}\t{latin}\n".encode())
        print(lang, len(entries), dest.stat().st_size)
