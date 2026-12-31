#ifndef ESA390_IO_H
#define ESA390_IO_H
#include <stdio.h>
#include <fcntl.h>
#include <unistd.h>
/* Virtual port numbers are local to the linked guest program. */
#define IO_PORTS 32
#define IO_ERROR (-1)
#define IO_OK 0
#define IO_EOF 1
int io_open(int port, const char *name, const char *mode);
int io_close(int port);
int io_read(int port, void *buffer, int count);
int io_write(int port, const void *buffer, int count);
int io_flush(int port);
long io_seek(int port, long offset, int origin);
long io_tell(int port);
int io_status(int port);
int inp(int port);
int inpw(int port);
int outp(int port, int value);
int outpw(int port, int value);
#define inb(p) inp(p)
#define inw(p) inpw(p)
#define outb(v,p) outp((p),(v))
#define outw(v,p) outpw((p),(v))
#define _open open
#define _close close
#define _read read
#define _write write
#define _lseek lseek
#define _fileno fileno
#define _isatty isatty
#endif
