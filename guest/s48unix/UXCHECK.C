#include "uxextra.h"
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <sys/time.h>
#include <sys/stat.h>
#include <sys/utsname.h>
#include <pwd.h>
#include <grp.h>
#include <syslog.h>
#include <dirent.h>
#include <locale.h>
#include <sys/select.h>
#include <sys/wait.h>
#include <arpa/inet.h>
int main(void) {
    struct timeval t;
    struct utsname host;
    struct passwd *pw;
    struct stat info;
    struct dirent *entry;
    DIR *d;
    FILE *f;
    fd_set fs;
    unsigned char ip[4];
    char text[16];
    gid_t groups[1];
    if (!getcwd(text,2) || strcmp(text,"A") || getcwd(text,1)) return 13;
    if (getgroups(0,0)!=1 || getgroups(1,groups)!=1 || groups[0]!=getgid()) return 14;
    if (inet_pton(AF_INET,"192.0.10.255",ip)!=1) return 15;
    if (inet_pton(AF_INET,"1.2.3.256",ip)!=0 || inet_pton(AF_INET,"1.01.2.3",ip)!=0) return 16;
    if (inet_ntop(AF_INET,ip,text,4) || !inet_ntop(AF_INET,ip,text,16)) return 17;
    if (strcmp(text,"192.0.10.255")) return 18;
    if (gettimeofday(&t,0) || t.tv_sec<=0 || t.tv_usec<0 || t.tv_usec>=1000000) return 1;
    printf("EPOCH %ld\n",t.tv_sec);
    if (uname(&host) || strcmp(host.machine,"ESA390")) return 2;
    pw=getpwuid(getuid());
    if (!pw || strcmp(pw->pw_name,"MAIN") || getpwuid(0)) return 3;
    if (!getgrnam("CMS") || getgrnam("ROOT")) return 4;
    if (!setlocale(0,"C") || setlocale(0,"invalid")) return 5;
    f=fopen("UXCHECK C A","r");
    if (!f || fstat(fileno(f),&info) || info.st_size<=0 || ftell(f)!=0) return 6;
    if (fclose(f)) return 7;
    d=opendir("A");
    if (!d) return 8;
    entry=readdir(d);
    if (!entry || !entry->d_name[0]) return 9;
    rewinddir(d);
    if (closedir(d)) return 10;
    FD_ZERO(&fs);
    FD_SET(2,&fs);
    if (!FD_ISSET(2,&fs) || FD_ISSET(3,&fs)) return 11;
    if (ntohs(htons(1234))!=1234 || WEXITSTATUS(512)!=2) return 12;
    openlog("SCM",0,LOG_USER);
    syslog(LOG_INFO,"%s","GUEST LOG");
    closelog();
    puts("S48 UNIX OK");
    return 0;
}
