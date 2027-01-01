#ifndef ESA_UXSYS
#define ESA_UXSYS
/* CMS implementation of a deliberately small Unix interface. */
#include <stdio.h>
#include <stdlib.h>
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
#include <langinfo.h>

static int digits(char *p, int length) {
    int value;
    value = 0;
    while (length > 0) {
        if (*p < '0' || *p > '9') return -1;
        value = value * 10 + (*p - '0');
        p++;
        length--;
    }
    return value;
}

static int leap(int year) {
    return year%4 == 0 && (year%100 != 0 || year%400 == 0);
}

/* Parse CP's UTC Instant. Reject timestamps outside signed guest time_t. */
int gettimeofday(struct timeval *tv, void *zone) {
    char *result[1], *s;
    int y, m, d, i, days, sec, usec;
    int lengths[12] = {31,28,31,30,31,30,31,31,30,31,30,31};
    if (!tv || zone) return -1;
    if (guest_command("CP","QUERY TIME",result,1) || return_count()!=1) return -1;
    s=result[0];
    if (strlen(s)<20 || s[10]!='T' || s[strlen(s)-1]!='Z') return -1;
    y=digits(s,4);
    m=digits(s+5,2);
    d=digits(s+8,2);
    if (y<1970 || y>2038 || m<1 || m>12 || d<1 || d>31) return -1;
    days=d-1;
    for (i=1970;i<y;i++) days+=365+leap(i);
    if (leap(y)) lengths[1]=29;
    for (i=1;i<m;i++) days+=lengths[i-1];
    sec=digits(s+11,2)*3600+digits(s+14,2)*60+digits(s+17,2);
    if (days>24855 || (days==24855 && sec>11647)) return -1;
    usec=0;
    if (s[19]=='.') {
        i=0;
        while (i<6 && s[20+i]!='Z') {
            usec=usec*10+digits(s+20+i,1);
            i++;
        }
        while (i<6) { usec*=10; i++; }
    }
    tv->tv_sec=days*86400+sec;
    tv->tv_usec=usec;
    return 0;
}

long time(long *out) {
    struct timeval t;
    if (gettimeofday(&t,0)) return -1;
    if (out) *out=t.tv_sec;
    return t.tv_sec;
}

static char login_name[9];
static struct passwd current_user;
static struct group current_group;
static char *group_members[2];

char *getlogin(void) {
    char *rows[1];
    if (guest_command("CP","QUERY USERID",rows,1) || return_count()!=1) return 0;
    if (strlen(rows[0])>8) return 0;
    strcpy(login_name,rows[0]);
    return login_name;
}

/* Private one-user view. Neither ID conveys permission to CP. */
uid_t getuid(void) { return 1000; }
uid_t geteuid(void) { return getuid(); }
gid_t getgid(void) { return 1000; }
gid_t getegid(void) { return getgid(); }

struct passwd *getpwuid(uid_t id) {
    if (id!=getuid() || !getlogin()) return 0;
    current_user.pw_name=login_name;
    current_user.pw_passwd="*";
    current_user.pw_uid=id;
    current_user.pw_gid=getgid();
    current_user.pw_gecos=login_name;
    current_user.pw_dir="A";
    current_user.pw_shell="CMS";
    return &current_user;
}
struct passwd *getpwnam(const char *name) {
    if (!name || !getlogin() || strcmp(login_name,name)) return 0;
    return getpwuid(getuid());
}
struct group *getgrgid(gid_t id) {
    if (id!=getgid() || !getlogin()) return 0;
    group_members[0]=login_name;
    group_members[1]=0;
    current_group.gr_name="CMS";
    current_group.gr_passwd="*";
    current_group.gr_gid=id;
    current_group.gr_mem=group_members;
    return &current_group;
}
struct group *getgrnam(const char *name) {
    if (!name || strcmp(name,"CMS")) return 0;
    return getgrgid(getgid());
}
int uname(struct utsname *out) {
    if (!out) return -1;
    strcpy(out->sysname,"VM/ESA");
    strcpy(out->nodename,"CMS");
    strcpy(out->release,"0.84.1");
    strcpy(out->version,"Educational System");
    strcpy(out->machine,"ESA390");
    return 0;
}
int fstat(int fd, struct stat *info) {
    long pos, length;
    if (!info || isatty(fd)) return -1;
    pos=lseek(fd,0,SEEK_CUR);
    if (pos<0) return -1;
    length=lseek(fd,0,SEEK_END);
    if (lseek(fd,pos,SEEK_SET)!=pos || length<0) return -1;
    memset(info,0,sizeof(struct stat));
    info->st_mode=S_IFREG;
    info->st_size=length;
    info->st_nlink=1;
    info->st_uid=getuid();
    info->st_gid=getgid();
    return 0;
}
DIR *opendir(const char *mode) {
    char cmd[24];
    DIR *d;
    if (!mode || strlen(mode)!=1 || *mode<'A' || *mode>'Z') return 0;
    d=calloc(1,sizeof(DIR));
    if (!d) return 0;
    strcpy(cmd,"FILELIST * * ");
    strcat(cmd,mode);
    if (guest_command("CMS",cmd,d->files,128)) { free(d); return 0; }
    d->count=return_count();
    return d;
}
struct dirent *readdir(DIR *d) {
    if (!d || d->index>=d->count) return 0;
    strncpy(d->entry.d_name,d->files[d->index],31);
    d->entry.d_name[31]=0;
    d->index++;
    d->entry.d_ino=d->index;
    return &d->entry;
}
void rewinddir(DIR *d) { if (d) d->index=0; }
int closedir(DIR *d) { if (!d) return -1; free(d); return 0; }

static int logmask=255;
static char logname[33];
void openlog(const char *name,int options,int facility) {
    if (!name) name="";
    strncpy(logname,name,32);
    logname[32]=0;
}
int setlogmask(int mask) {
    int old;
    old=logmask;
    if (mask) logmask=mask;
    return old;
}
void syslog(int priority,const char *format,const char *text) {
    if (format && text && !strcmp(format,"%s") && (logmask & LOG_MASK(priority & 7)))
        fprintf(stderr,"%s: %s\n",logname,text);
}
void closelog(void) { logname[0]=0; }
char *setlocale(int category,const char *locale) {
    if (!locale || !*locale || !strcmp(locale,"C") || !strcmp(locale,"POSIX")) return "C";
    return 0;
}
char *nl_langinfo(nl_item code) {
    if (code==CODESET) return "C";
    return "";
}
#endif
