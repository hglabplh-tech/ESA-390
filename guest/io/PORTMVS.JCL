//PORTJOB JOB
//C EXEC PGM=CC
//SYSIN DD *
#include <stdio.h>
#include <string.h>
/* ANSI C90 virtual file ports. The guest driver resolves each name. */

static FILE *ports[32];

static int active(int port) {
    if (port < 0 || port >= 32) return 0;
    return ports[port] != 0;
}

int io_open(int port, const char *name, const char *mode) {
    FILE *f;
    if (port < 0 || port >= 32) return (-1);
    if (active(port) || !name || !mode) return (-1);
    f = fopen(name,mode);
    if (!f) return (-1);
    ports[port] = f;
    return 0;
}

int io_close(int port) {
    FILE *f;
    if (!active(port)) return (-1);
    f = ports[port];
    ports[port] = 0;
    return fclose(f);
}

int io_status(int port) {
    if (!active(port)) return (-1);
    if (ferror(ports[port])) return (-1);
    if (feof(ports[port])) return 1;
    return 0;
}

int io_read(int port, void *buffer, int count) {
    int n;
    if (!active(port) || count < 0) return (-1);
    if (!count) return 0;
    if (!buffer) return (-1);
    n = fread(buffer,1,count,ports[port]);
    if (n == 0 && ferror(ports[port])) return (-1);
    return n;
}

int io_write(int port, const void *buffer, int count) {
    int n;
    if (!active(port) || count < 0) return (-1);
    if (!count) return 0;
    if (!buffer) return (-1);
    n = fwrite(buffer,1,count,ports[port]);
    if (n == 0 && ferror(ports[port])) return (-1);
    return n;
}

int io_flush(int port) {
    if (!active(port)) return (-1);
    return fflush(ports[port]);
}

long io_tell(int port) {
    if (!active(port)) return (-1);
    return ftell(ports[port]);
}

long io_seek(int port, long offset, int origin) {
    if (!active(port)) return (-1);
    if (fseek(ports[port],offset,origin)) return (-1);
    return io_tell(port);
}

int inp(int port) {
    if (!active(port)) return (-1);
    return fgetc(ports[port]);
}

int outp(int port, int value) {
    if (!active(port)) return (-1);
    return fputc(value & 255,ports[port]);
}

/* The high byte comes first. Short reads consume any available byte. */
int inpw(int port) {
    int hi, lo;
    hi = inp(port);
    if (hi < 0) return (-1);
    lo = inp(port);
    if (lo < 0) return (-1);
    return hi * 256 + lo;
}

int outpw(int port, int value) {
    if (outp(port,(value >> 8) & 255) < 0) return (-1);
    if (outp(port,value & 255) < 0) return (-1);
    return value & 65535;
}
/* Use a scratch PORTDATA assignment. Mode wb replaces its contents. */


int main(void) {
    char row[80], result[80];
    int p;
    p = 7;
    memset(row,0,80);
    if (io_open(-1,"DD:PORTDATA","wb") != -1) return 1;
    if (io_open(32,"DD:PORTDATA","wb") != -1) return 2;
    if (io_open(p,"DD:PORTDATA","wb")) return 3;
    if (io_open(p,"DD:PORTDATA","wb") != -1) return 4;
    if (outpw(p,0xc1c2) != 0xc1c2) return 5;
    if (outp(p,0xc3) < 0) return 6;
    if (io_write(p,row,77) != 77 || io_tell(p) != 80) return 7;
    if (io_flush(p) || io_close(p)) return 8;
    if (io_close(p) != -1) return 9;
    if (io_open(p,"DD:PORTDATA","rb")) return 10;
    if (inpw(p) != 0xc1c2 || inp(p) != 0xc3) return 11;
    if (io_seek(p,0,SEEK_SET) != 0) return 12;
    if (io_read(p,result,80) != 80) return 13;
    if (memcmp(result+3,row,77)) return 14;
    if (inp(p) != -1 || io_status(p) != 1) return 15;
    if (io_close(p)) return 16;
    puts("PORT OK");
    return 0;
}
/*
//GO EXEC PGM=CRUN
//PORTDATA DD DSN=PORT.SCRATCH,DISP=(NEW,CATLG,DELETE),VOL=SER=MVSTST,
// SPACE=(TRK,(1,0)),DCB=(RECFM=FB,LRECL=80,BLKSIZE=800)
