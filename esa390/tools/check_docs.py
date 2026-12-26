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
        if line.startswith("(deftest ") and ':doc "' not in line:
            errors.append((path.name, i+1, "missing test description"))


def anchors(path):
    """Collect Markdown heading fragments for local guide links."""
    titles = re.findall(r"^#+ +(.+)", path.read_text(encoding="utf-8"), re.M)
    return {re.sub(r"[^\w -]", "", t.lower()).replace(" ", "-") for t in titles}


guides = {p for p in root.rglob("*.md")
          if not {"historical", "target", ".git"}.intersection(p.relative_to(root).parts)
          # Generated third-party license notices are not project guides.
          and p.parent != root / "api/java/legal"}
source_count = 0
for suffix, marker in [("*.clj", ";;"), ("*.java", "//")]:
    for path in root.rglob(suffix):
        if {"historical", "target", ".git"}.intersection(path.relative_to(root).parts):
            continue
        source_count += 1
        refs = re.findall(marker + r".*?([\w./-]+\.md)", path.read_text(encoding="utf-8"))
        if not refs or any((root / ref).resolve() not in guides for ref in refs):
            errors.append((path.name, "missing or invalid guide reference", refs))
print(f"{source_count} Clojure and Java file headers checked")
links = 0
incoming = set()
for path in sorted(guides):
    outgoing = set()
    for target in re.findall(r"\]\(([^ )]+)", path.read_text(encoding="utf-8")):
        if target.startswith(("http:", "https:", "mailto:")):
            continue
        links += 1
        name, _, fragment = target.partition("#")
        dest = (path.parent / name).resolve() if name else path
        if not dest.exists():
            errors.append((path.name, target, "missing local documentation target"))
        elif dest in guides:
            if fragment and fragment not in anchors(dest):
                errors.append((path.name, target, "missing heading"))
            if dest != path:
                outgoing.add(dest)
                incoming.add(dest)
    if not outgoing:
        errors.append((path.name, "no link to another guide"))
for path in sorted(guides - incoming):
    errors.append((path.name, "no incoming guide link"))
print(f"{links} local documentation links across {len(guides)} guides checked")
print(f"{total} functions checked, {len(errors)} discrepancies")
for error in errors:
    print(*error)
raise SystemExit(bool(errors))
