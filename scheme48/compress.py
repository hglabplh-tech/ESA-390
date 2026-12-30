#!/usr/bin/env python3
"""Pack CMS members as named, zlib-compressed HET tape files. Never overwrite."""
import argparse, hashlib, re, struct, zlib
from pathlib import Path
root=Path(__file__).resolve().parent
def pack(out, files):
    previous=0
    def record(data):
        nonlocal previous
        if data is None:
            out.write(struct.pack('<HHBB',0,previous,64,0))
            previous=0
            return
        wire=zlib.compress(data,9)
        for start in range(0,len(wire),60000):
            chunk=wire[start:start+60000]
            flags=1 | (128 if not start else 0) | (32 if start+len(chunk)==len(wire) else 0)
            out.write(struct.pack('<HHBB',len(chunk),previous,flags,0))
            out.write(chunk)
            previous=len(chunk)
    directory=['CMSHET1']
    for name,(mode,data) in files.items():
        directory.append(f'{name} {mode} {len(data)} {hashlib.sha256(data).hexdigest()}')
    record(('\n'.join(directory)+'\n').encode('ascii'))
    record(None)
    for mode,data in files.values():
        for start in range(0,len(data),1048576):
            record(data[start:start+1048576])
        record(None)
    record(None)

if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument('output',type=Path)
    p.add_argument('--deck',type=Path,default=root/'deck')
    p.add_argument('--no-image',action='store_true')
    a=p.parse_args()
    files={}
    for f in sorted(a.deck.iterdir()):
        if f.name.startswith('.'):continue
        if not re.fullmatch(r'[A-Z0-9@$#]{1,8}\.[A-Z0-9@$#]{1,8}',f.name) or not f.is_file() or f.is_symlink():
            p.error('Expected FN.FT text member: '+str(f))
        raw=f.read_bytes()
        if raw.decode('utf-8').startswith(('ESABIN1 ','ESATEXT1 ','ESAMOD1 ','ESAIR1 ')): p.error('Reserved text envelope')
        files[f.name.replace('.',' ')]=('TEXT',raw)
    if not a.no_image:
        if 'S48INIT IMAGE' in files:p.error('Duplicate S48INIT IMAGE')
        files['S48INIT IMAGE']=('BINARY',(root/'bootstrap/initial.image-32').read_bytes())
    if not 1<=len(files)<=512 or any(not 0<len(b)<=3145719 for _,b in files.values()) or sum(len(b) for _,b in files.values())>16777216:
        p.error('Empty or oversized tape members')
    with a.output.open('xb') as out: pack(out,files)
    print(len(files),'CMS files',a.output.stat().st_size,'HET bytes')
