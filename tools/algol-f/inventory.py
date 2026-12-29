"""Audit UTF-8 card images and build a direct dependency index."""
from pathlib import Path
import sys, csv, hashlib, re
root=Path(sys.argv[1])
files=sorted(p for p in root.iterdir() if p.suffix.lower() in {'.mac','.asm'})
macros=set('ALGOL DSTABLE SGIEX001 IEXCHAR IEXCGEN IEXENTRY'.split())
system=set('IEZREGS IEZBITS DCBD DCB IHBERMAC SAVE RETURN GETMAIN FREEMAIN FREEPOOL OPEN CLOSE GET PUT READ WRITE CHECK NOTE POINT SPIE TIME LINK XCTL WTO'.split())
frags=set('FSAREA WORKAREA WAEXT IEX60000 IEX50002 IEX50003 IEX50004 IEX50005 IEX50006 IEX5000C'.split())
with open('members.csv','w',newline='') as m,open('references.csv','w',newline='') as r:
 w=csv.writer(m); ref=csv.writer(r)
 w.writerow(['member','role','cards','sha256']);ref.writerow(['member','line','operation','operand','category'])
 for f in files:
  rows=f.read_text(encoding='utf-8').splitlines()
  role='macro' if f.stem in macros else 'copy' if f.stem in frags else 'assemble'
  w.writerow([f.name,role,len(rows),hashlib.sha256(f.read_bytes()).hexdigest()])
  cont=False;proto=False
  for i,x in enumerate(rows,1):
   if len(x)!=80:raise ValueError((f,i,len(x)))
   if x.startswith(('*','.*')):continue
   skip=cont;cont=x[71]!=' '
   if skip:continue
   fields=x[:71].split();n=int(x[0]!=' ')
   if len(fields)<=n:continue
   op=fields[n];arg=fields[n+1] if len(fields)>n+1 else ''
   if proto:proto=False;continue
   if op=='MACRO':proto=True;continue
   kind=None
   if op=='COPY':kind='copy' if arg in {p.stem for p in files} else 'missing copy'
   elif op in macros:kind='local macro'
   elif op in system:kind='external macro'
   elif op=='DSTABLE':kind='missing definition'
   elif op in ['CSECT','ENTRY','EXTRN']:kind='linkage'
   if kind:ref.writerow([f.name,i,op,fields[0] if op=='CSECT' else arg,kind])
