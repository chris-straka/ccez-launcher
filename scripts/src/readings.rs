//! Offline wallpaper annotations. Keep source credits and refresh commands in README.md.
use anyhow::{Context, Result, ensure};
use flate2::{Compression, GzBuilder, read::MultiGzDecoder};
use serde::{Deserialize, de::DeserializeOwned};
use std::collections::BTreeMap;
use std::fs::{self, File};
use std::io::{BufRead, BufReader, Read, Write};
use std::path::Path;
use unicode_general_category::{GeneralCategory::*, get_general_category};
use unicode_normalization::{UnicodeNormalization, char::canonical_combining_class};

fn save(name: &str, contents: &str) -> Result<()> {
    let path = Path::new("app/src/main/assets").join(format!("{name}.tsv.gz"));
    // Match gzip's original filename (minus .gz), zero timestamp and standard compression.
    let mut gz = GzBuilder::new()
        .filename(format!("{name}.tsv"))
        .write(Vec::new(), Compression::default());
    gz.write_all(contents.as_bytes())?;
    let bytes = gz.finish()?;
    fs::write(&path, &bytes).with_context(|| format!("writing {}", path.display()))?;
    println!(
        "{name} {} rows, {} bytes",
        contents.lines().count(),
        bytes.len()
    );
    Ok(())
}

fn letter(c: char) -> bool {
    matches!(
        get_general_category(c),
        UppercaseLetter | LowercaseLetter | TitlecaseLetter | ModifierLetter | OtherLetter
    )
}

fn first_cluster(word: &str) -> &str {
    let mut conjunct = false;
    for (i, c) in word.char_indices() {
        if i != 0
            && !conjunct
            && !matches!(
                get_general_category(c),
                NonspacingMark | SpacingMark | EnclosingMark
            )
        {
            return &word[..i];
        }
        conjunct = c == '्';
    }
    word
}

// Bracket the first sound for highlighting. Keep the romanization unchanged.
fn mark(lang: &str, shown: &str, latin: &str) -> String {
    let chars: Vec<_> = latin.chars().collect();
    let vowel = chars
        .iter()
        .take_while(|&&c| {
            letter(c) || c.is_numeric() && !matches!(get_general_category(c), DecimalNumber)
        })
        .position(|c| "aeiouāēīōūăĕŏãẽĩõũŕáİı".contains(c.to_lowercase().next().unwrap()));
    let mut end;
    if lang == "ar" {
        if latin.starts_with("l-") && shown.starts_with("ال") {
            return latin.into();
        }
        end = if vowel == Some(1) { 2 } else { 1 };
    } else if let Some(v) = vowel {
        end = v + 1;
        let cluster = first_cluster(shown);
        if chars[v] == 'a' {
            if matches!(chars.get(end..end + 2), Some(['͠', 'i' | 'u'])) {
                end += 2;
            } else if matches!(chars.get(end), Some('i' | 'u'))
                && cluster.contains(['ऐ', 'औ', 'ै', 'ौ'])
            {
                end += 1;
            }
        }
        if cluster.contains('ं')
            && !chars[..end].contains(&'͠')
            && matches!(chars.get(end), Some('ṅ' | 'ñ' | 'ṇ' | 'n' | 'm'))
        {
            end += 1;
        }
    } else {
        return latin.into();
    }
    while end < chars.len() && canonical_combining_class(chars[end]) != 0 {
        end += 1;
    }
    format!(
        "[{}]{}",
        chars[..end].iter().collect::<String>(),
        chars[end..].iter().collect::<String>()
    )
}

#[derive(Deserialize)]
struct Word {
    word: String,
    lang_code: String,
    #[serde(default)]
    forms: Vec<Form>,
}

#[derive(Deserialize)]
struct Form {
    form: String,
    #[serde(default)]
    tags: Vec<String>,
}

fn annotation(item: Word, lang: &str) -> Option<(String, String, String)> {
    let script = |s: &str| {
        s.chars().any(|c| {
            if lang == "ar" {
                matches!(c, 'ء'..='غ' | 'ف'..='ي')
            } else {
                matches!(c, 'ऄ'..='ह')
            }
        })
    };
    let word: String = item.word.nfc().collect();
    if item.lang_code != lang || !script(&word) {
        return None;
    }
    let latin = &item.forms.iter().find(|f| f.tags == ["romanization"])?.form;
    if !letter(latin.chars().next()?)
        || script(latin)
        || latin.chars().count() == 1 && word.chars().count() > 1
    {
        return None;
    }
    let mut shown = word.clone();
    if lang == "ar"
        && let Some(form) = item
            .forms
            .iter()
            .find(|f| f.tags.iter().any(|tag| tag == "canonical"))
    {
        let marked: String = form.form.nfc().collect();
        if marked
            .chars()
            .filter(|c| !matches!(c, '\u{064b}'..='\u{0652}' | '\u{0670}'))
            .eq(word.chars())
        {
            shown = marked;
        }
    }
    if [&word, &shown, latin]
        .iter()
        .any(|s| s.contains(['\r', '\n', '\t']))
    {
        return None;
    }
    let marked = mark(lang, &shown, latin);
    Some((word, shown, marked))
}

pub fn alphabet(lang: &str, file: &str) -> Result<()> {
    let mut entries = BTreeMap::new();
    let input = BufReader::new(MultiGzDecoder::new(File::open(file)?));
    for line in input.lines() {
        let line = line?;
        if !line.contains("\"romanization\"") {
            continue;
        }
        if let Some((word, shown, latin)) = annotation(serde_json::from_str(&line)?, lang) {
            // Dictionary order chooses the first reading for each spelling.
            if word != shown {
                entries
                    .entry(word)
                    .or_insert_with(|| (shown.clone(), latin.clone()));
            }
            entries.entry(shown).or_insert((String::new(), latin));
        }
    }
    ensure!(!entries.is_empty(), "no {lang} entries in {file}");
    let mut table = String::new();
    for (word, (shown, latin)) in entries {
        table.push_str(&format!("{word}\t{shown}\t{latin}\n"));
    }
    save(&format!("alphabet-{lang}"), &table)
}

fn load<T: DeserializeOwned>(file: &str) -> Result<T> {
    let mut zip = zip::ZipArchive::new(File::open(file)?)?;
    let mut data = String::new();
    zip.by_index(0)?.read_to_string(&mut data)?;
    Ok(serde_json::from_str(data.trim_start_matches('\u{feff}'))?)
}

#[derive(Deserialize)]
struct Dictionary {
    characters: Vec<Kanji>,
}
#[derive(Deserialize)]
struct Kanji {
    literal: String,
    #[serde(rename = "readingMeaning")]
    meaning: Option<ReadingMeaning>,
}
#[derive(Deserialize)]
struct ReadingMeaning {
    groups: Vec<Group>,
}
#[derive(Deserialize)]
struct Group {
    meanings: Vec<Meaning>,
}
#[derive(Deserialize)]
struct Meaning {
    lang: String,
    value: String,
}
#[derive(Deserialize)]
struct Entry {
    text: String,
    reading: String,
    furigana: Vec<Run>,
}
#[derive(Deserialize)]
struct Run {
    ruby: String,
    #[serde(default)]
    rt: String,
}

fn row(entry: &Entry) -> Option<Vec<&str>> {
    let runs = &entry.furigana;
    // The core handles single kanji and bare kana. Reject misaligned segments.
    if runs.iter().filter(|r| !r.rt.is_empty()).count() < 2
        || runs.iter().map(|r| r.ruby.as_str()).collect::<String>() != entry.text
        || runs
            .iter()
            .map(|r| if r.rt.is_empty() { &r.ruby } else { &r.rt })
            .map(String::as_str)
            .collect::<String>()
            != entry.reading
    {
        return None;
    }
    let mut fields = vec![entry.text.as_str(), &entry.reading];
    fields.extend(runs.iter().flat_map(|r| [r.ruby.as_str(), &r.rt]));
    Some(fields)
}

pub fn letters(furigana: &str, kanjidic: &str) -> Result<()> {
    let mut table = String::new();
    let mut append = |fields: &[&str]| -> Result<()> {
        ensure!(
            fields.iter().all(|s| !s.contains(['\t', '\n', '\r'])),
            "invalid Japanese TSV field"
        );
        table.push_str(&fields.join("\t"));
        table.push('\n');
        Ok(())
    };
    for c in load::<Dictionary>(kanjidic)?.characters {
        if let Some(meaning) = c.meaning
            && let Some(gloss) = meaning
                .groups
                .into_iter()
                .flat_map(|g| g.meanings)
                .find(|m| m.lang == "en")
            && !gloss.value.is_empty()
        {
            append(&[&c.literal, &gloss.value])?;
        }
    }
    for entry in load::<Vec<Entry>>(furigana)? {
        if let Some(fields) = row(&entry) {
            append(&fields)?;
        }
    }
    ensure!(!table.is_empty(), "empty Japanese dictionary");
    save("letter-readings", &table)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn highlights_the_first_sound() {
        assert_eq!(mark("hi", "कौन", "kaun"), "[kau]n");
        assert_eq!(mark("hi", "हिंदी", "hindī"), "[hin]dī");
        assert_eq!(mark("hi", "क्या", "kyā"), "[kyā]");
        assert_eq!(mark("ar", "البيت", "l-bayt"), "l-bayt");
        assert_eq!(mark("ar", "بَرْد", "bard"), "[ba]rd");
        assert_eq!(mark("ar", "بْرد", "brad"), "[b]rad");
    }
    #[test]
    fn canonical_must_preserve_spelling() {
        let item: Word = serde_json::from_str(r#"{"word":"بيت","lang_code":"ar","forms":[{"form":"bayt","tags":["romanization"]},{"form":"بَيْت","tags":["canonical"]}]}"#).unwrap();
        assert_eq!(
            annotation(item, "ar").unwrap(),
            ("بيت".into(), "بَيْت".into(), "[ba]yt".into())
        );
    }
    #[test]
    fn runs_round_trip_with_bare_kana() {
        let mut entry: Entry = serde_json::from_str(r#"{"text":"取引き","reading":"とりひき","furigana":[{"ruby":"取","rt":"とり"},{"ruby":"引","rt":"ひ"},{"ruby":"き"}]}"#).unwrap();
        assert_eq!(
            row(&entry).unwrap().join("\t"),
            "取引き\tとりひき\t取\tとり\t引\tひ\tき\t"
        );
        entry.reading = "とりひく".into();
        assert!(row(&entry).is_none());
    }
}
