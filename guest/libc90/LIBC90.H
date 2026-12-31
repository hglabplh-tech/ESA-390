#ifndef ESA_LIBC90_H
#define ESA_LIBC90_H
#include <stddef.h>
/* Paths are writable guest strings. A result may point into the argument. */
char *basename(char *path);
char *dirname(char *path);
size_t strlcpy(char *dst, const char *src, size_t capacity);
size_t strlcat(char *dst, const char *src, size_t capacity);
char *strsep(char **cursor, const char *separators);
char *strcasestr(const char *text, const char *needle);
#endif
