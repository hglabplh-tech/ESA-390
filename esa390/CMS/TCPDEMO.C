/* TCPIP.md - run against an operator-enabled echo server. */
#include <stdio.h>
#include <string.h>
int main(void) {
    char reply[6];
    FILE *net = fopen("TCPIP:127.0.0.1:7000", "r+b");
    if (!net) return 8;
    if (fwrite("hello",1,5,net)!=5) { fclose(net); return 8; }
    if (fread(reply,1,5,net)!=5) { fclose(net); return 8; }
    reply[5]=0;
    fclose(net);
    puts(reply);
    return strcmp(reply,"hello")!=0;
}
