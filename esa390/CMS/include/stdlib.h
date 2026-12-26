/* Runtime-owned storage survives until free or program termination. */
#ifndef ESA_STDLIB_H
#define ESA_STDLIB_H
#include <stddef.h>
#define EXIT_SUCCESS 0
#define EXIT_FAILURE 1
void *malloc(size_t size);
void *memalloc(size_t size); /* Project alias for malloc. */
void *calloc(size_t count, size_t width);
void *realloc(void *old, size_t size);
void free(void *ptr);
int abs(int n);
int atoi(const char *text);
int system(const char *line);
void exit(int rc);
#endif
