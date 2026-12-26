/* All spans must fit a live guest allocation. */
#ifndef ESA_STRING_H
#define ESA_STRING_H
#include <stddef.h>
void *memset(void *dest, int value, size_t count);
void *memcpy(void *dest, const void *src, size_t count);
void *memmove(void *dest, const void *src, size_t count);
int memcmp(const void *left, const void *right, size_t count);
size_t strlen(const char *src);
char *strcpy(char *dest, const char *src);
char *strncpy(char *dest, const char *src, size_t count);
char *strcat(char *dest, const char *src);
int strcmp(const char *left, const char *right);
int strncmp(const char *left, const char *right, size_t count);
#endif
