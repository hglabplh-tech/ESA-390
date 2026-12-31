#ifndef ESA_UXEXTRA
#define ESA_UXEXTRA
#include "uxsys.h"
#include <sys/socket.h>
#include <arpa/inet.h>

/* A is the default disk in this CMS subset. */
char *getcwd(char *buf, size_t capacity) {
    if (!buf || capacity<2) return 0;
    strcpy(buf,"A");
    return buf;
}

int getgroups(int capacity, gid_t *ids) {
    if (!capacity) return 1;
    if (capacity<1 || !ids) return -1;
    ids[0]=getgid();
    return 1;
}

/* Validate all four components before modifying the caller's address. */
int inet_pton(int family, const char *src, void *output) {
    unsigned char bytes[4];
    int i, n, value;
    if (family!=AF_INET || !src || !output) return -1;
    for (i=0;i<4;i++) {
        value=0;
        n=0;
        while (*src>='0' && *src<='9') {
            if (++n>3 || (n>1 && !value)) return 0;
            value=value*10+(*src-'0');
            if (value>255) return 0;
            src++;
        }
        if (!n) return 0;
        bytes[i]=value;
        if (i<3) {
            if (*src!='.') return 0;
            src++;
        }
    }
    if (*src) return 0;
    memcpy(output,bytes,4);
    return 1;
}

const char *inet_ntop(int family,const void *src,char *out,socklen_t size) {
    const unsigned char *addr;
    char tmp[16];
    int i, pos, v;
    if (family!=AF_INET || !src || !out) return 0;
    addr=src;
    pos=0;
    for (i=0;i<4;i++) {
        if (i) tmp[pos++]='.';
        v=addr[i] & 255;
        if (v>=100) tmp[pos++]='0'+v/100;
        if (v>=10) tmp[pos++]='0'+v/10%10;
        tmp[pos++]='0'+v%10;
    }
    if (size<=pos) return 0;
    tmp[pos]=0;
    strcpy(out,tmp);
    return out;
}
#endif
