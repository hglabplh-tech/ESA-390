"""Port the fixed storage area to the 24-bit monitor. Card numbers refer to the pinned source tape."""
from pathlib import Path as P
import re
r=P('rt830')
def lines(n):return (r/n).read_text().splitlines()
jumps=iter([x for x in lines('IHIFSA.ASSEMBLE')[284:309] if x[0]!='*'])
for i,l in enumerate(lines('IHIFSA.ASSEMBLE'),1):
 if 282<=i<=309 or i==417 or i in [1799,1800,2157]:continue
 if i==269:print("         USING IHIFSARA,R13")
 if i==269:
  for t in lines('FSAREA.MACRO'):
   if re.match(r'^ +(?:NOP +0|BCR +0,0|MVC +0)',t):print(next(jumps));continue
   print(t)
  continue
 if i==271:print(*lines('FSACONV.MACRO'),sep='\n');continue
 if i==394:print('         B     TERMA');continue
 if i==395 or i in [266,267]:continue
 if i==492:print('         GETMAIN R,LV=(R2)\n         ST    R1,STORAGE');continue
 if i==1170:print('         LA    R0,SPDALG\n         GETMAIN R,LV=(0)');continue
 if 1546<=i<=1628:
  if i==1546: print('TRACEA   B     TERMA')
  continue
 if 1690<=i<=1707 and 'A(IHIIOR' in l:print(l[:9]+'DC    A(TERMA)');continue
 if i==1710:
  print('IHIFSAIN LA    R13,RTSAVE\n         SR    R1,R1\n         SAVE  (14,12)');continue
 if i==1723:
  print('RTSAVE   DS    18F\n         LTORG\nIHIFSARB DS    0D');continue
 if 1801<=i<1907: continue
 if i==1907:print('ALGIN1   SR    CDSA,CDSA');continue
 if 1910<=i<=1916:
  if i==1910: print('         MVC   4(4,PBT),PGMID')
  continue
 if 1919<=i<1944:
  if i==1919:print("PGMID    DC    CL4'MAIN'")
  continue
 if 1948<=i<1994 or 2001<=i<2149 or 2164<=i<2233 or 2246<=i<2259:continue
 if i==2259:print('DSTABLEL EQU   36\n         IEZREGS\n         END   IHIFSAIN');break
 print(l)
