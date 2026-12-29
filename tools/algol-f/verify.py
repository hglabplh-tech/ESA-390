"""Check the evidence of expansion independently of instruction assembly."""
from pathlib import Path
import re,sys
d=Path(sys.argv[1])
reports=(d/'probe.txt').read_text().splitlines()
units=[line.split()[0] for line in reports if ' EXPANDED ' in line]
if len(set(units))!=14:sys.exit('Incomplete expansion')
for unit in units:
 text=(d/'expanded'/(unit+'.asm')).read_text()
 if re.search(r'&[A-Z]|\s(?:AIF|SET[ABC])\s',text):sys.exit('Check substitutions in '+unit)
 for expected in {'OPTIONS':["SIZE DC F'262144'"],'IEX50':['FSAREA EQU *',"XFA EQU X'40'"],'IEX51':["DSTABLE DC 0F'0'",'DSTABLEL EQU *-DSTABLE']}.get(unit,[]):
  if expected not in [' '.join(line.split()) for line in text.splitlines()]:sys.exit('Missing '+expected)
import hashlib
for f in (Path(__file__).parent/'reference.sha256').read_text().splitlines():
 digest,name=f.split()
 if hashlib.sha256((d/'objects'/name).read_bytes()).hexdigest()!=digest:sys.exit('Changed deck '+name)
if len(list((d/'objects').glob('*.TEXT')))!=14:sys.exit('Expected 14 TEXT decks')
print('14 expansion reports, five model statements and three reference decks verified')
