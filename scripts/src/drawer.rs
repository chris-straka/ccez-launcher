//! Parse adb's raw instrumentation blocks, including multiline stack traces.
use anyhow::{Context, Result, ensure};
use regex::Regex;
use std::collections::BTreeMap;

const CLASS: &str = "uk.ccez.launcher.DrawerSwipeCloseTest";
const TESTS: &[(&str, &str)] = &[
    (
        "swipeDownRightAfterOpeningClosesTheDrawer",
        "a swipe down within 300 ms of the swipe up that opened the drawer, during its open animation, closes it",
    ),
    (
        "swipeDownAfterTheDrawerHasSettledClosesIt",
        "a swipe down after the open animation has settled, list at its top, closes the drawer",
    ),
    (
        "swipeDownAfterScrollingBackToTheTopClosesTheDrawer",
        "scrolled back to the top by a swipe, the next swipe down closes the drawer",
    ),
    (
        "swipeDownWithTheListScrolledPartwayOnlyScrolls",
        "with the list scrolled partway, a swipe down only scrolls it",
    ),
    (
        "aSwipeDownThatReachesTheTopFromBelowStaysOpen",
        "a swipe down that starts below the top and carries the list there leaves the drawer open",
    ),
    (
        "swipeUpInTheDrawerStillScrollsTheList",
        "a swipe up in the drawer still scrolls the list",
    ),
    (
        "swipeRightInTheDrawerStillOpensTheHiddenSpace",
        "a swipe right in the drawer still opens the hidden space",
    ),
];

#[derive(Default)]
struct Outcome {
    code: i32,
    stack: String,
}

fn outcomes(text: &str) -> BTreeMap<(&str, &str), Outcome> {
    let mut all = BTreeMap::new();
    let (mut class, mut name, mut in_stack) = ("", "", false);
    let mut stack = String::new();
    for line in text.lines() {
        if let Some(field) = line.strip_prefix("INSTRUMENTATION_STATUS: ") {
            let (key, value) = field.split_once('=').unwrap_or((field, ""));
            in_stack = key == "stack";
            match key {
                "class" => class = value,
                "test" => name = value,
                "stack" => stack = value.into(),
                _ => (),
            }
        } else if let Some(status) = line.strip_prefix("INSTRUMENTATION_STATUS_CODE: ") {
            if !class.is_empty() && !name.is_empty() {
                all.insert(
                    (class, name),
                    Outcome {
                        code: status.trim().parse().unwrap_or(99),
                        stack: std::mem::take(&mut stack),
                    },
                );
            }
            (class, name, in_stack) = ("", "", false);
            stack.clear();
        } else if in_stack {
            stack.push('\n');
            stack.push_str(line);
        }
    }
    all
}

fn kind(code: i32) -> String {
    match code {
        1 => "didn't finish",
        -1 => "error",
        -2 => "failed",
        -3 => "ignored",
        -4 => "skipped (assumption failed)",
        _ => return format!("status {code}"),
    }
    .into()
}

pub fn check(text: &str, min: usize, known: &str) -> Result<()> {
    let results = outcomes(text);
    let mut ok = true;
    for &(name, description) in TESTS {
        let outcome = results.get(&(CLASS, name));
        if outcome.is_some_and(|r| r.code == 0) {
            println!("PASS  {name}: {description}");
            continue;
        }
        ok = false;
        let reason = outcome.map_or_else(|| "didn't run".into(), |r| kind(r.code));
        println!("FAIL  {name}: {reason}: {description}");
        if let Some(r) = outcome {
            let mut lines = r.stack.lines().map(str::trim).filter(|l| !l.is_empty());
            for line in lines.next().into_iter().chain(
                lines
                    .filter(|l| l.contains("DrawerSwipeCloseTest.kt"))
                    .take(2),
            ) {
                println!("      {}", line.chars().take(300).collect::<String>());
            }
        }
    }
    let mut allowed = BTreeMap::new();
    for line in known
        .lines()
        .map(str::trim)
        .filter(|l| !l.is_empty() && !l.starts_with('#'))
    {
        let (case, file) = line
            .split_once(char::is_whitespace)
            .context("invalid known failure entry")?;
        allowed.insert(case, file.trim());
    }
    let mut bad = vec![];
    let mut excused = vec![];
    for ((class, name), outcome) in results {
        if matches!(outcome.code, 0 | 1 | -3 | -4) || class == CLASS {
            continue;
        }
        let short = class.rsplit('.').next().unwrap();
        let location = Regex::new(&format!(r"\(({}\.kt:\d+)\)", regex::escape(short)))?;
        let file = location
            .captures(&outcome.stack)
            .and_then(|c| c.get(1))
            .map_or("?", |m| m.as_str());
        let first: String = outcome
            .stack
            .trim()
            .lines()
            .next()
            .unwrap_or("")
            .chars()
            .take(200)
            .collect();
        let line = format!("{}: {short}.{name} at {file}: {first}", kind(outcome.code));
        if outcome.code == -2 && allowed.get(format!("{class}#{name}").as_str()) == Some(&file) {
            excused.push(line);
        } else {
            bad.push(line);
        }
    }
    let total = Regex::new(r"(?m)^(?:OK \((\d+) tests?\)|Tests run: (\d+),\s+Failures: \d+)")?
        .captures(text)
        .and_then(|c| c.get(1).or_else(|| c.get(2)))
        .and_then(|n| n.as_str().parse::<usize>().ok())
        .unwrap_or(0);
    if text.is_empty() || total < min {
        ok = false;
        println!("FAIL  every other UI test passes: {total} tests ran, fewer than {min}");
    } else if !bad.is_empty() {
        ok = false;
        println!("FAIL  every other UI test passes: {} failed", bad.len());
        for line in bad {
            println!("      {line}");
        }
    } else {
        let note = if excused.is_empty() {
            String::new()
        } else {
            format!(
                ", {} failing where they fail on main too (known-failures.txt)",
                excused.len()
            )
        };
        println!("PASS  every other UI test passes ({total} tests ran{note})");
        for line in excused {
            println!("      {line}");
        }
    }
    ensure!(ok, "UI gate failed");
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn require_all_cases_and_exact_known_failure_location() {
        let pass = TESTS.iter().map(|(name,_)|format!("INSTRUMENTATION_STATUS: class={CLASS}\nINSTRUMENTATION_STATUS: test={name}\nINSTRUMENTATION_STATUS_CODE: 0\n")).collect::<String>();
        let all = format!("{pass}OK (39 tests)\n");
        assert!(check(&all, 39, "").is_ok());
        assert!(check(&all, 40, "").is_err());
        assert!(check(&all.replacen("CODE: 0", "CODE: -3", 1), 39, "").is_err());
        let failed = format!(
            "{pass}INSTRUMENTATION_STATUS: class=ui.Test\nINSTRUMENTATION_STATUS: test=tap\nINSTRUMENTATION_STATUS: stack=timeout\n at ui.Test.tap(Test.kt:42)\nINSTRUMENTATION_STATUS_CODE: -2\nTests run: 39, Failures: 1\n"
        );
        assert!(check(&failed, 39, "ui.Test#tap Test.kt:42").is_ok());
        assert!(check(&failed, 39, "ui.Test#tap Test.kt:43").is_err());
    }
}
