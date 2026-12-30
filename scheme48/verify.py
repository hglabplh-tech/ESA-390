"""Compare release members to the archive, independently of the CMS staging tool."""
from pathlib import Path
import hashlib, sys, tarfile
base=Path(__file__).parent
def check(ok,reason):
    if not ok:
        raise ValueError(reason)
up=Path(sys.argv[1])
check(hashlib.sha256(up.read_bytes()).hexdigest()=='6ef5a9f3fca14110b0f831b45801d11f9bdfb6799d976aa12e4f8809daf3904c','wrong source archive')
counts={'H':0,'C':0}
with tarfile.open(up) as source:
    for spec in (base/'deck/S48MAP.DATA').read_text().splitlines():
        name,kind,path=spec.split()
        if path in ('sysdep.h','scheme48arch.h'):
            continue
        check(source.extractfile('scheme48-1.9.3/c/'+path).read()==(base/'deck'/(name+'.'+kind)).read_bytes(),path)
        counts[kind]+=1
    check(counts=={'H':44,'C':38},'incomplete source list')
    check(source.extractfile('scheme48-1.9.3/build/initial.image-32').read()==(base/'bootstrap/initial.image-32').read_bytes(),'wrong image')
print('Byte comparison passed for 38 C sources, 44 headers and initial.image-32')
