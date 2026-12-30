mod drawer;
mod readings;

use anyhow::{Context, Result, bail, ensure};
use regex::Regex;
use std::{env, fs, io};

fn button(xml: &str) -> Result<(i64, i64)> {
    let doc = roxmltree::Document::parse(xml)?;
    let bounds = doc
        .descendants()
        .find(|n| n.has_tag_name("node") && n.attribute("content-desc") == Some("Sketchpad"))
        .and_then(|n| n.attribute("bounds"))
        .context("Sketchpad not ready")?;
    let re = Regex::new(r"^\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]$")?;
    let groups = re.captures(bounds).context("invalid bounds")?;
    let n = |i: usize| groups[i].parse::<i32>().map(i64::from);
    Ok(((n(1)? + n(3)?).div_euclid(2), (n(2)? + n(4)?).div_euclid(2)))
}

fn count(html: &str) -> Result<usize> {
    let n = Regex::new(r#"<div class="counter">(\d+)</div>"#)?
        .captures(html)
        .context("missing instrumentation count")?[1]
        .parse()?;
    ensure!(n > 0, "no instrumented tests ran");
    Ok(n)
}

fn perf(json: &str, cold: u64, home: u64) -> Result<()> {
    let baseline: serde_json::Value = serde_json::from_str(json)?;
    let mut ok = true;
    for (name, got) in [("cold_ms", cold), ("home_ms", home)] {
        let base = baseline[name]
            .as_u64()
            .with_context(|| format!("missing {name}"))?;
        if got as u128 * 4 > base as u128 * 5 {
            println!("perf: {name} {got} ms is over 25% slower than the baseline {base} ms");
            ok = false;
        }
    }
    ensure!(ok, "performance regression");
    Ok(())
}

fn main() -> Result<()> {
    let args: Vec<_> = env::args().skip(1).collect();
    match args
        .iter()
        .map(String::as_str)
        .collect::<Vec<_>>()
        .as_slice()
    {
        ["alphabet-readings", arabic, hindi] => {
            readings::alphabet("ar", arabic)?;
            readings::alphabet("hi", hindi)?;
        }
        ["letter-readings", furigana, kanji] => readings::letters(furigana, kanji)?,
        ["count", path] => println!(
            "instrumented tests ran: {}",
            count(&fs::read_to_string(path)?)?
        ),
        ["perf", cold, home] => perf(
            &fs::read_to_string("perf-baseline.json")?,
            cold.parse()?,
            home.parse()?,
        )?,
        ["button"] => {
            let (x, y) = button(&io::read_to_string(io::stdin())?)?;
            println!("{x} {y}");
        }
        ["drawer", log, min, known] => {
            let data = fs::read(log)?;
            drawer::check(
                &String::from_utf8_lossy(&data),
                min.parse()?,
                &fs::read_to_string(known)?,
            )?;
        }
        [] | ["--help" | "help" | "-h"] => print!("{}", include_str!("../usage.txt")),
        _ => bail!("invalid arguments\n{}", include_str!("../usage.txt")),
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn check_report_and_limits() {
        assert_eq!(count(r#"<div class="counter">13</div>"#).unwrap(), 13);
        assert!(count(r#"<div class="counter">0</div>"#).is_err());
        assert!(count("<html/>").is_err());
        let base = r#"{"cold_ms":700,"home_ms":150}"#;
        assert!(perf(base, 875, 187).is_ok());
        assert!(perf(base, 876, 187).is_err());
        assert!(perf(base, 875, 188).is_err());
    }

    #[test]
    fn center_only_an_actual_button() {
        let xml =
            r#"<hierarchy><node content-desc="Sketchpad" bounds="[10,9][21,22]"/></hierarchy>"#;
        assert_eq!(button(xml).unwrap(), (15, 15));
        assert!(button("<hierarchy/>").is_err());
        assert!(button("bad").is_err());
    }
}
