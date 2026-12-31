#ifndef ESA_UXSELECT
#define ESA_UXSELECT
#include <sys/time.h>
#define FD_SETSIZE 64
typedef struct { unsigned char bits[64]; } fd_set;
#define FD_ZERO(s) memset((s),0,sizeof(fd_set))
#define FD_SET(n,s) ((s)->bits[(n)]=1)
#define FD_CLR(n,s) ((s)->bits[(n)]=0)
#define FD_ISSET(n,s) ((s)->bits[(n)]!=0)
#endif
