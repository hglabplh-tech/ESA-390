from recover import blocks
import sys,hashlib
assert hashlib.sha256(open(sys.argv[1],"rb").read()).hexdigest()=="1bd026c6e0058d6b72c8dbd7fcdab72a6d56644a6a06cdee190d0fcab7d39d05"
from pathlib import Path
import re
for k in [10,13]:
 a=[b for j,b in blocks(sys.argv[1]) if j==k]
 d=a[2]
 members={d[m.start()+8:m.start()+11]:m.group().decode('cp037').strip() for m in re.finditer(rb'[\xc1-\xc9\xd1-\xd9\xe2-\xe9\xf0-\xf9\x40]{8}(?=...\x0f\x02\x01)',d,re.S)}
 print({v:k.hex() for k,v in members.items()})
 data={}
 for b in a[3:]:
  i=8
  while i+12<=len(b):
   key=((int.from_bytes(b[i+4:i+6],"big")-int.from_bytes(a[3][12:14],"big"))*30+int.from_bytes(b[i+6:i+8],"big")).to_bytes(2,"big")+b[i+8:i+9];n=int.from_bytes(b[i+10:i+12],'big');i+=12
   if key in members: name=members[key];data[name]=b''
   if n:data[name]+=b[i:i+n]
   i+=n
 for name,b in data.items():
  assert len(b)%80==0
  Path('rt830/'+name+('.ASSEMBLE' if k==10 else '.MACRO')).write_text(''.join(b[i:i+80].decode('cp037')+'\n' for i in range(0,len(b),80)))
