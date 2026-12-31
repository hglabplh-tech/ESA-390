/* Guest byte strings, returned pointers and bounded buffers. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
int main(void) {
    char buf[40], dst[40], raw[3], *p, *end, *state;
    strcpy(buf, "Alpha,beta");
    if (strchr(buf, ',') != buf+5 || index(buf,'p') != buf+2) return 1;
    if (strrchr(buf,'a') != buf+9 || rindex(buf,0) != buf+10) return 2;
    if (strstr(buf,"bet") != buf+6 || strchr(buf,'z')) return 3;
    if (strspn(buf,"Al")!=2 || strcspn(buf,",")!=5) return 4;
    if (strpbrk(buf,"x,") != buf+5) return 5;
    if (strcasecmp("foo","FOO") || strncasecmp("abc","AB",2)) return 6;
    if (stpcpy(dst,"foo")!=dst+3) return 7;
    strncat(dst,"Bar",2);
    if (strcmp(dst,"fooBa")) return 8;
    p=strdup(dst);
    if (!p || strcmp(p,dst)) return 9;
    free(p);
    raw[0]='A'; raw[1]='B'; raw[2]='C';
    if (strnlen(raw,3)!=3 || strncmp(raw,"ABC",3)) return 10;
    p=strndup(raw,3);
    if (!p || strcmp(p,"ABC")) return 11;
    free(p);
    bzero(dst,40);
    bcopy(raw,dst,3);
    if (bcmp(raw,dst,3) || memchr(dst,'C',3)!=dst+2) return 12;
    if (memccpy(dst,buf,'l',5)!=dst+2 || dst[2]!='C') return 13;
    if (strcmp(strtok(buf,","),"Alpha")) return 14;
    strcpy(dst,"one:two");
    if (strcmp(strtok_r(dst,":",&state),"one")) return 15;
    if (strcmp(strtok(0,","),"beta") || strtok(0,",")) return 16;
    if (strcmp(strtok_r(0,":",&state),"two")) return 17;
    if (strtol(" -0x2ax",&end,0)!=-42 || *end!='x') return 18;
    if (strtoul("052",0,0)!=42 || atol("42")!=42) return 19;
    if (labs(-42)!=42 || ffs(8)!=4 || ffs(0)!=0) return 20;
    if (!isascii(65) || toascii(193)!=65 || !isblank(9)) return 21;
    puts("UNIX OK");
    return 0;
}
