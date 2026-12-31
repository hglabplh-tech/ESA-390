#ifndef ESA_UXTIME
#define ESA_UXTIME
#ifdef ESA_FD_POLL
#define HAVE_POLL_H 1
#define HAVE_POLL 1
#endif
#include <sys/types.h>
struct timeval { long tv_sec; long tv_usec; };
struct itimerval { struct timeval it_interval; struct timeval it_value; };
#define ITIMER_REAL 0
#define ITIMER_VIRTUAL 1
#define ITIMER_PROF 2
int gettimeofday(struct timeval *tv, void *zone);
long time(long *out);
#endif
