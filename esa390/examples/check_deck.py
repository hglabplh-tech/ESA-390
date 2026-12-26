"""Independent structural check of multi.obj. Use python3 without -O."""
from pathlib import Path
b = Path(__file__).with_name("multi.obj").read_bytes()
assert len(b) == 560
cards = [b[i:i+80] for i in range(0,len(b),80)]
def num(x):
    return int.from_bytes(x,"big")
for i,c in enumerate(cards,1):
    assert c[0]==2 and c[72:].decode("cp037")==f"{i:08d}"
assert [c[1:4].decode("cp037") for c in cards]==["ESD","ESD","TXT","TXT","RLD","RLD","END"]
images={}
for i,name in enumerate(["MAIN","DATA"],1):
    sd,txt=cards[i-1],cards[i+1]
    assert sd[16:24].decode("cp037").strip()==name and sd[24]==0
    assert num(sd[14:16])==num(txt[14:16])==i
    assert num(txt[5:8])==0
    n=num(sd[29:32])
    assert n==num(txt[10:12])
    images[i]=bytearray(txt[16:16+n])
assert images[1].hex()=="183507fe0000000041100000"
assert images[2].hex()=="00000002000000004118000000000000"
bases={1:0x1000,2:0x2000}
for r in cards[4:6]:
    assert num(r[10:12])==8 and r[20]==12
    ref,pos,addr=num(r[16:18]),num(r[18:20]),num(r[21:24])
    buf=images[pos]
    buf[addr:addr+4]=(num(buf[addr:addr+4])+bases[ref]).to_bytes(4,"big")
assert num(images[1][4:8])==0x2000 and num(images[2][:4])==0x1002
assert num(cards[-1][14:16])==1 and num(cards[-1][5:8])==0
print("PASS: seven records, two images, two address adjustments, entry MAIN+0")
