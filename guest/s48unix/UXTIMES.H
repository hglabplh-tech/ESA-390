#ifndef ESA_UXTIMES
#define ESA_UXTIMES
#include <sys/types.h>
struct tms { clock_t tms_utime, tms_stime, tms_cutime, tms_cstime; };
#endif
