#ifndef ESA_UXPWD
#define ESA_UXPWD
#include <sys/types.h>
struct passwd { char *pw_name; char *pw_passwd; uid_t pw_uid; gid_t pw_gid;
 char *pw_gecos; char *pw_dir; char *pw_shell; };
char *getlogin(void);
struct passwd *getpwnam(const char *name);
struct passwd *getpwuid(uid_t id);
uid_t getuid(void);
uid_t geteuid(void);
gid_t getgid(void);
gid_t getegid(void);
#endif
