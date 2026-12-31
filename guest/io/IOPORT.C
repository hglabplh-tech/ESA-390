/* ANSI C90 virtual file ports. The guest driver resolves each name. */
#include "io.h"
static FILE *ports[IO_PORTS];

static int active(int port) {
    if (port < 0 || port >= IO_PORTS) return 0;
    return ports[port] != 0;
}

int io_open(int port, const char *name, const char *mode) {
    FILE *f;
    if (port < 0 || port >= IO_PORTS) return IO_ERROR;
    if (active(port) || !name || !mode) return IO_ERROR;
    f = fopen(name,mode);
    if (!f) return IO_ERROR;
    ports[port] = f;
    return IO_OK;
}

int io_close(int port) {
    FILE *f;
    if (!active(port)) return IO_ERROR;
    f = ports[port];
    ports[port] = 0;
    return fclose(f);
}

int io_status(int port) {
    if (!active(port)) return IO_ERROR;
    if (ferror(ports[port])) return IO_ERROR;
    if (feof(ports[port])) return IO_EOF;
    return IO_OK;
}

int io_read(int port, void *buffer, int count) {
    int n;
    if (!active(port) || count < 0) return IO_ERROR;
    if (!count) return 0;
    if (!buffer) return IO_ERROR;
    n = fread(buffer,1,count,ports[port]);
    if (n == 0 && ferror(ports[port])) return IO_ERROR;
    return n;
}

int io_write(int port, const void *buffer, int count) {
    int n;
    if (!active(port) || count < 0) return IO_ERROR;
    if (!count) return 0;
    if (!buffer) return IO_ERROR;
    n = fwrite(buffer,1,count,ports[port]);
    if (n == 0 && ferror(ports[port])) return IO_ERROR;
    return n;
}

int io_flush(int port) {
    if (!active(port)) return IO_ERROR;
    return fflush(ports[port]);
}

long io_tell(int port) {
    if (!active(port)) return IO_ERROR;
    return ftell(ports[port]);
}

long io_seek(int port, long offset, int origin) {
    if (!active(port)) return IO_ERROR;
    if (fseek(ports[port],offset,origin)) return IO_ERROR;
    return io_tell(port);
}

int inp(int port) {
    if (!active(port)) return IO_ERROR;
    return fgetc(ports[port]);
}

int outp(int port, int value) {
    if (!active(port)) return IO_ERROR;
    return fputc(value & 255,ports[port]);
}

/* The high byte comes first. Short reads consume any available byte. */
int inpw(int port) {
    int hi, lo;
    hi = inp(port);
    if (hi < 0) return IO_ERROR;
    lo = inp(port);
    if (lo < 0) return IO_ERROR;
    return hi * 256 + lo;
}

int outpw(int port, int value) {
    if (outp(port,(value >> 8) & 255) < 0) return IO_ERROR;
    if (outp(port,value & 255) < 0) return IO_ERROR;
    return value & 65535;
}
