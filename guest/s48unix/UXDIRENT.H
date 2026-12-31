#ifndef ESA_UXDIRENT
#define ESA_UXDIRENT
struct dirent { unsigned long d_ino; char d_name[32]; };
typedef struct { int index; int count; char *files[128]; struct dirent entry; } DIR;
DIR *opendir(const char *mode);
struct dirent *readdir(DIR *dir);
int closedir(DIR *dir);
void rewinddir(DIR *dir);
#endif
