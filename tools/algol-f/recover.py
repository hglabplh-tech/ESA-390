"""Recover FB80 members from the original ALGOL F Level 2.1 source tape."""
import sys,hashlib,urllib.request,pathlib
import zipfile,zlib,struct,bz2
def blocks(z):
 b=zipfile.ZipFile(z).read('Algol_F_Level_2_1_Source.het')
 i=k=0
 while i<len(b):
  n,_,flag,_=struct.unpack_from('<HHBB',b,i);i+=6
  data=b[i:i+n];i+=n
  if flag&64:k+=1;continue
  yield k,[lambda a:a,zlib.decompress,bz2.decompress][flag&3](data)

if __name__=='__main__':
 dest=pathlib.Path(sys.argv[1])
 dest.mkdir(parents=True,exist_ok=True)
 z=pathlib.Path(sys.argv[2]) if len(sys.argv)>2 else dest/'Algol_F_Level_2_1_Source.zip'
 if not z.exists():
  with urllib.request.urlopen('https://www.jaymoseley.com/hercules/downloads/archives/Algol_F_Level_2_1_Source.zip',timeout=90) as response,z.open('xb') as f:f.write(response.read())
 if hashlib.sha256(z.read_bytes()).hexdigest()!='1bd026c6e0058d6b72c8dbd7fcdab72a6d56644a6a06cdee190d0fcab7d39d05':sys.exit('Wrong tape archive')
 records=[b for k,b in blocks(z) if k==13]
 directory=records[2]
 for name,n in [('FSAREA',134),('DSTABLE',67)]:
  pos=directory.index(name.ljust(8).encode('cp037'))+8
  data=next(b[20:-12] for b in records[3:] if b[14:17]==directory[pos:pos+3])
  if len(data)!=80*n:sys.exit('Invalid record length')
  text=''.join(data[i:i+80].decode('cp037')+'\n' for i in range(0,len(data),80))
  if text.replace('\n','').encode('cp037')!=data:sys.exit('Conversion mismatch')
  with (dest/(name+'.mac')).open('x',encoding='utf-8',newline='') as f:f.write(text)
  print(name,n,hashlib.sha256(data).hexdigest())
