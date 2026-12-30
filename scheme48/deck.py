"""Stage exact upstream members. Generate only the target configuration and map."""
from pathlib import Path
import tarfile, hashlib, sys
archive=Path(sys.argv[1])
if hashlib.sha256(archive.read_bytes()).hexdigest()!='6ef5a9f3fca14110b0f831b45801d11f9bdfb6799d976aa12e4f8809daf3904c':
    raise ValueError('Expected upstream 1.9.3 tarball')
out=Path(__file__).parent/'deck'
with tarfile.open(archive) as tar:
    def data(name):
        return tar.extractfile('scheme48-1.9.3/c/'+name).read()
    aliases=[]
    checks=[]
    for line in (out/'S48MAP.DATA').read_text().splitlines():
        n,ft,path=line.split()
        if path in ('sysdep.h','scheme48arch.h'):
            body=data(path+'.in')
            for k,v in [('SIZEOF_VOID_P','4'),('BITS_PER_BYTE','8'),('S48_GC_TWOSPACE','1'),('HAVE_STDINT_H','1'),('HAVE_STDIO_H','1'),('HAVE_STDLIB_H','1'),('HAVE_STRING_H','1'),('WORDSIZE','32')]:
                body=body.replace(('#undef '+k).encode(),('#define '+k+' '+v).encode())
        else:
            body=data(path)
            checks.append(hashlib.sha256(body).hexdigest()+'  '+n+'.'+ft)
        (out/(n+'.'+ft)).write_bytes(body)
        if ft=='H':
            aliases.append(path+' '+n)
            if '/' in path and path.startswith(('bibop/','net/','ffi-test/','posix/')):
                aliases.append(path.split('/')[-1]+' '+n)
        elif n.startswith(('S48V','S48O')): aliases.append(n+' DEFINE __COMPILING_SCHEME48_ITSELF__ 1')
    (out/'CHEADERS.MAP').write_text('\n'.join(aliases)+'\n')
    (out.parent/'UPSTREAM.sha256').write_text('\n'.join(checks)+'\n')
