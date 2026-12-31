#ifndef ESA_UXLOCAL
#define ESA_UXLOCAL
#include <sys/socket.h>
struct sockaddr_un { sa_family_t sun_family; char sun_path[108]; };
#endif
