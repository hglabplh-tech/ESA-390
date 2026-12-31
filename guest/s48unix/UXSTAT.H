#ifndef ESA_UXSTAT
#define ESA_UXSTAT
#include <sys/types.h>
struct stat { dev_t st_dev; ino_t st_ino; mode_t st_mode; nlink_t st_nlink;
 uid_t st_uid; gid_t st_gid; off_t st_size; time_t st_atime, st_mtime, st_ctime; };
#define S_IFMT 61440
#define S_IFDIR 16384
#define S_IFREG 32768
#define S_ISDIR(m) (((m)&S_IFMT)==S_IFDIR)
#define S_ISREG(m) (((m)&S_IFMT)==S_IFREG)
#define S_IRUSR 256
#define S_IWUSR 128
#define S_IXUSR 64
int fstat(int fd, struct stat *info);
#endif
