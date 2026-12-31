"""Generate self-contained job inputs for stations without a guest header disk."""
from pathlib import Path
import re
root = Path(__file__).resolve().parent
def read(name):
    return (root/name).read_text(encoding="ascii")
source = read('IOPORT.C') + read('PORTTEST.C')
source = source.replace('#include "io.h"', '').replace('#include <string.h>', '')
for name, value in re.findall(r'^#define (IO_\w+) (.+)$', read('IO.H'), re.M):
    source = re.sub(r'\b'+name+r'\b',value,source)
source = source.replace('inw(p)','inpw(p)').replace('inb(p)','inp(p)')
source = re.sub(r'out([wb])\((0x[0-9a-f]+),p\)',lambda m:'outp'+('w' if m[1]=='w' else '')+'(p,'+m[2]+')',source)
source = '#include <stdio.h>\n#include <string.h>\n'+source
(root/'PORTALL.C').write_text(source)
(root/'PORTMVS.JCL').write_text("""//PORTJOB JOB
//C EXEC PGM=CC
//SYSIN DD *
"""+source+"""/*
//GO EXEC PGM=CRUN
//PORTDATA DD DSN=PORT.SCRATCH,DISP=(NEW,CATLG,DELETE),VOL=SER=MVSTST,
// SPACE=(TRK,(1,0)),DCB=(RECFM=FB,LRECL=80,BLKSIZE=800)
""")
