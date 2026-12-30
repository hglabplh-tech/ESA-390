"""Package an absolute module and its runtime as ordinary in-stream JCL data."""
import base64,sys,textwrap
from pathlib import Path
src,program,runtime=map(Path,sys.argv[1:])
def cards(file):
    return '\n'.join(textwrap.wrap(base64.b64encode(file.read_bytes()).decode(),72))
print(f"""//DEMO JOB
//BUILD EXEC PGM={program.stem}
//STEPLIB DD *
{cards(program)}
/*
//SYSPRINT DD SYSOUT=*
//SYSIN DD *
{src.read_text().rstrip()}
/*
//GO EXEC PGM=LOADER
//{runtime.stem} DD *
{cards(runtime)}
/*""")
