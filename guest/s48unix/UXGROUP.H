#ifndef ESA_UXGROUP
#define ESA_UXGROUP
#include <sys/types.h>
struct group { char *gr_name; char *gr_passwd; gid_t gr_gid; char **gr_mem; };
struct group *getgrgid(gid_t id);
struct group *getgrnam(const char *name);
#endif
