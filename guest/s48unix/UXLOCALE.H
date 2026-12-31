#ifndef ESA_UXLOCALE
#define ESA_UXLOCALE
#define LC_ALL 0
#define LC_CTYPE 1
#define LC_NUMERIC 2
#define LC_TIME 3
char *setlocale(int category,const char *locale);
#endif
