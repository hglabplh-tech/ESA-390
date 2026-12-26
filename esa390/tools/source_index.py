"""Generate the maintenance map and check unique resource paths for the offline JAR."""
from pathlib import Path
import re
root = Path(__file__).resolve().parents[1]
seen = {}
for d in 'src CICS/src CMS native examples CICS VSE MVS'.split():
    for path in (root/d).rglob('*'):
        if not path.is_file() or path.suffix in ('.md','.py','.clj') or path.name == '.DS_Store':
            continue
        key = str(path.relative_to(root/d))
        if key in seen:
            raise ValueError(f'Duplicate resource {key}: {path}, {seen[key]}')
        seen[key] = path

lines = ['# ESA/390 source index', '',
         'Follow a file link to inspect the implementation. Summaries come from file headers. '
         'Clojure function contracts precede their parameter lists.', '',
         '[Commands](COMMANDS.md) · [Maintenance](MAINTENANCE.md) · [Object decks](docs/OBJECT-DECK.md) · [State](STATE.md)', '',
         '## Verification', '',
         'Run `python3 tools/source_index.py` and `python3 tools/check_docs.py`. '
         'These checks detect resource collisions, local links, missing Clojure metadata and docstrings, '
         'spacing errors and missing test descriptions. Run the [documentation profile](DOCUMENTATION.md) for strict JavaDoc validation.', '']
for directory in ['src','CICS/src','java','test','CICS/test','tools','CICS/kernel','CMS','MVS','VSE','examples','native']:
    group = []
    for path in sorted((root/directory).rglob('*')):
        if not path.is_file() or path.suffix.lower() not in {'.clj','.java','.c','.cobol','.copy','.fortran','.h','.asm','.assemble','.exec','.xedit','.mac','.rexx','.jcl','.panel','.py','.sh'}:
            continue
        text = path.read_text(errors='replace')
        title = next((x.strip('; *') for x in text.splitlines()[:12] if x.startswith((';; ','/** ','/* ','* '))), '')
        if path.suffix == '.clj':
            title = title.split(' — ')[-1]
        title = title.replace('|','/').replace('[','(').replace(']',')')[:160] or path.suffix[1:].upper()
        rel = path.relative_to(root)
        group.append(f'| [{rel}]({rel}) | {title} |')
    if group:
        lines.extend(['## '+directory,'','| Source | Summary or type |','|---|---|',*group,''])
(root/'SOURCES.md').write_text('\n'.join(lines)+'\n')
