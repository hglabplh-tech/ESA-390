#ifndef ESA_UXWAIT
#define ESA_UXWAIT
#include <sys/types.h>
#define WNOHANG 1
#define WUNTRACED 2
#define WEXITSTATUS(s) (((s)>>8)&255)
#define WIFEXITED(s) (((s)&127)==0)
#define WTERMSIG(s) ((s)&127)
#define WIFSIGNALED(s) (WTERMSIG(s)!=0 && WTERMSIG(s)!=127)
#define WIFSTOPPED(s) (((s)&255)==127)
#define WSTOPSIG(s) WEXITSTATUS(s)
#endif
