"""Audit top-level Clojure function docs and definition spacing in the working tree."""
from pathlib import Path
import re
root = Path(__file__).resolve().parents[1]
errors = []
total = 0
for path in sorted(root.rglob("*.clj")):
    if {"historical", "target", ".git"}.intersection(path.relative_to(root).parts):
        continue
    text = path.read_text(encoding="utf-8")
    lines = text.splitlines()
    for i, line in enumerate(lines):
        if not re.match(r"^\((defn-?|def|deftest|defrecord|defonce) ", line):
            continue
        j = i
        while j and lines[j-1].startswith(";;"):
            j -= 1
        if any(s.strip() and not s.startswith(";;") for s in lines[:j]):
            k = j
            while k and not lines[k-1].strip():
                k -= 1
            if j - k != 2:
                errors.append((path.name, i+1, "expected two empty lines before definition block"))
        if line.startswith("(defn"):
            total += 1
            if ":static " not in line or ":edit " not in line or not lines[i+1].lstrip().startswith('"'):
                errors.append((path.name, i+1, "missing metadata or docstring"))
# Follow relative Markdown links in the shipped documentation, excluding upstream archives.
links = 0
for path in root.rglob("*.md"):
    if {"historical", "target", ".git"}.intersection(path.relative_to(root).parts):
        continue
    for target in re.findall(r"\]\(([^ )]+)", path.read_text(encoding="utf-8")):
        if target.startswith(("http:", "https:", "#", "mailto:")):
            continue
        links += 1
        if not (path.parent / target.split("#")[0]).exists():
            errors.append((path.name, target, "missing local documentation target"))
# A public controller entry point needs an adjacent Javadoc contract.
source = root / "java/esa390/dasd/HostIO.java"
java_lines = source.read_text(encoding="utf-8").splitlines()
for i, line in enumerate(java_lines):
    if re.match(r"^    (?:@Override )?public .*\(", line) and not java_lines[i - 1].strip().endswith("*/"):
        errors.append((source.name, i + 1, "missing HostIO method documentation"))
print(f"{links} local documentation links checked")
print(f"{total} functions checked, {len(errors)} discrepancies")
for error in errors:
    print(*error)
raise SystemExit(bool(errors))
