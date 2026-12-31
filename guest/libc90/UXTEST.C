#include "libc90.h"
#include <stdio.h>
#include <string.h>
int main(void) {
    char a[40], b[8], *p;
    strcpy(a,"/tmp/demo///");
    if (strcmp(basename(a),"demo")) return 1;
    if (strcmp(dirname(a),"/tmp")) return 2;
    strcpy(a,"///");
    if (strcmp(basename(a),"/") || strcmp(dirname(a),"/")) return 3;
    if (strlcpy(b,"Abcdefgh",8)!=8 || strcmp(b,"Abcdefg")) return 4;
    if (strlcat(b,"yz",8)!=9 || strcmp(b,"Abcdefg")) return 5;
    if (strcasestr(b,"BC")!=b+1) return 6;
    strcpy(a,"first,,last");
    p=a;
    if (strcmp(strsep(&p,","),"first")) return 7;
    if (strcmp(strsep(&p,","),"")) return 8;
    if (strcmp(strsep(&p,","),"last") || p) return 9;
    if (strlcpy(b,"x",8)!=1 || strlcat(b,"yz",8)!=3) return 10;
    if (strcmp(b,"xyz")) return 11;
    puts("LIBC90 OK");
    return 0;
}
