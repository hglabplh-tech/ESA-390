"""Verify offline API links and fragments after running the documentation profile."""
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urlsplit


class Targets(HTMLParser):
    """Record local resources and named anchors from a generated API page."""

    def __init__(self):
        """Start a separate link and anchor inventory for this page."""
        super().__init__()
        self.links = []
        self.ids = set()

    def handle_starttag(self, tag, attrs):
        """Collect targets and references without executing scripts."""
        attrs = dict(attrs)
        if "id" in attrs:
            self.ids.add(attrs["id"])
        for attr in ("href", "src"):
            if attrs.get(attr):
                self.links.append(attrs[attr])


root = Path(__file__).resolve().parents[1] / "target/documentation"
pages = {}
for path in root.rglob("*.html"):
    parser = Targets()
    parser.feed(path.read_text(encoding="utf-8"))
    pages[path] = parser
errors = []
count = 0
for name in ("index.html", "functions.html", "java/index.html"):
    if root / name not in pages:
        errors.append(("missing page", name))
for path, page in pages.items():
    for ref in page.links:
        url = urlsplit(ref)
        if url.scheme or url.netloc:
            continue
        dest = (path.parent / unquote(url.path)).resolve() if url.path else path
        count += 1
        if not dest.is_relative_to(root) or not dest.exists():
            errors.append((path.name, ref))
        elif url.fragment and dest in pages and unquote(url.fragment) not in pages[dest].ids:
            errors.append((path.name, ref))
print(f"{len(pages)} HTML pages, {count} local references, {len(errors)} errors")
for item in errors[:20]:
    print(*item)
raise SystemExit(bool(errors))
