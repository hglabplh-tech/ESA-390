# File ports for ESA390 guest C90

A port is a program-local slot numbered 0 through 31 holding an open guest stream.
Choose a free number yourself. The guest driver resolves the name and enforces
the disk or dataset rules. These functions do not issue hardware instructions.

## CMS

Transfer IO.H, IOPORT.C and PORTCMS.C to an empty writable test disk as IO H A,
IOPORT C A and PORTCMS C A. Use text transfer. Run this read-only example first.

    CC IOPORT A (OBJECT
    CC PORTCMS A (OBJECT
    CLINK PREAD A PORTCMS IOPORT
    CRUN PREAD A

Expect CMS READ OK. To test writing, transfer PORTTEST.C too. **Use a fresh
scratch target. Opening with wb replaces the entire file.**

    FILEDEF PORTDATA DISK PORTDATA BIN A
    CC PORTTEST A (OBJECT
    CLINK PTEST A PORTTEST IOPORT
    CRUN PTEST A

Expect PORT OK. The test reopens the binary member, checks 80 bytes and EOF,
and checks invalid slots and double close. CMS uses its guest binary encoding.

## MVS and DOS/VSE

The same C program opens "DD:PORTDATA". PORTMVS.JCL binds the DD to an FB
dataset and PORTVSE.JCL uses a DLBL and extent. The supplied decks include
the C code. Review the volume, free space and extent before submission.
Use disposable volumes matching the examples. Regenerate with portdeck.py
after editing the C code. File ports expose the guest stream byte view.
Do not assume arbitrary record lengths or that every device permits seeking.

## Calls

Include "io.h" and link IOPORT once. Keep this header separate from Scheme
48's private header with the same name.

* io_open(p,name,mode) returns zero on success or -1 on failure. Close with
  io_close(p) and check its result. io_flush(p) flushes the guest stream.
* inp(p) and inpw(p) return unsigned bytes and big-endian words in an int.
  A short word consumes its first byte. On -1 check io_status(p) for IO_EOF
  or IO_ERROR. IO_OK means no reported error or EOF.
* outp(p,v) and outpw(p,v) return the masked value or -1. The aliases
  outb(v,p) and outw(v,p) take the value first. inb and inw take only p.
* io_read(p,buf,n) and io_write(p,buf,n) return byte counts or -1.
  Handle short transfers. A zero-byte read at EOF is normal.
* io_seek(p,offset,origin) returns the new byte position or -1.
  Use SEEK_SET, SEEK_CUR or SEEK_END. io_tell(p) reports the position.
* _open and related underscore aliases use file descriptors. Never pass a
  descriptor as a port number or vice versa.
