#!/usr/bin/env python3
"""Prints how many tests ran / failed / were skipped, from the JUnit XML files Gradle leaves behind.

Never fails the job (exit 0 always): it only makes the numbers easy to read, so a green run can be recorded in the plan
with its real test counts. Usage: summarize_test_results.py <label> <dir-or-glob-root> [more roots...]
"""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

label = sys.argv[1] if len(sys.argv) > 1 else "tests"
roots = [Path(p) for p in sys.argv[2:]] or [Path("app/build")]
tests = failures = errors = skipped = files = 0
failed_names = []
for root in roots:
    for xml in sorted(root.rglob("*.xml")):
        try:
            tree = ET.parse(xml)
        except ET.ParseError:
            continue
        for suite in ([tree.getroot()] if tree.getroot().tag == "testsuite" else tree.getroot().iter("testsuite")):
            files += 1
            tests += int(suite.get("tests", 0))
            failures += int(suite.get("failures", 0))
            errors += int(suite.get("errors", 0))
            skipped += int(suite.get("skipped", 0))
            for case in suite.iter("testcase"):
                if case.find("failure") is not None or case.find("error") is not None:
                    failed_names.append(f"{case.get('classname')}.{case.get('name')}")
line = f"{label}: {tests} tests in {files} suites, {failures} failed, {errors} errors, {skipped} skipped"
print(line)
for name in failed_names[:50]:
    print("  FAILED:", name)
out = Path("build-report")
out.mkdir(exist_ok=True)
with open(out / "test-summary.txt", "a", encoding="utf-8") as fh:
    fh.write(line + "\n")
    for name in failed_names[:50]:
        fh.write(f"  FAILED: {name}\n")
sys.exit(0)
