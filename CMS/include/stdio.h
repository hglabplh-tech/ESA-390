/* The guest uses opaque stream numbers. No JVM or host descriptor is exposed. */
#ifndef ESA_STDIO_H
#define ESA_STDIO_H
#include <stddef.h>
typedef struct guest_file FILE;
#define stdin ((FILE *)1)
#define stdout ((FILE *)2)
#define stderr ((FILE *)3)
#define EOF (-1)
#define SEEK_SET 0
#define SEEK_CUR 1
#define SEEK_END 2
/* Open resolves the name in the current session. Close checks publication. */
FILE *fopen(const char *name, const char *mode);
int fclose(FILE *stream);
int fflush(FILE *stream);
int feof(FILE *stream);
int ferror(FILE *stream);
void clearerr(FILE *stream);
void perror(const char *prefix);
long ftell(FILE *stream);
int fseek(FILE *stream, long offset, int origin);
void rewind(FILE *stream);
/* Counts refer to complete items. Card streams use 80 bytes per binary card. */
size_t fread(void *dest, size_t width, size_t count, FILE *stream);
size_t fwrite(const void *src, size_t width, size_t count, FILE *stream);
int getc(FILE *stream);
int fgetc(FILE *stream);
int getchar(void);
char *fgets(char *dest, int capacity, FILE *stream);
int putc(int c, FILE *stream);
int fputc(int c, FILE *stream);
int putchar(int c);
int puts(const char *line);
int fputs(const char *text, FILE *stream);
/* Integer, character, string and output pointer conversions. */
int printf(const char *format, ...);
int fprintf(FILE *stream, const char *format, ...);
int sprintf(char *dest, const char *format, ...);
int scanf(const char *format, ...);
int fscanf(FILE *stream, const char *format, ...);
int sscanf(const char *src, const char *format, ...);
#endif
