/* Run on an empty test disk. Does not replace an existing named target. */
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <fcntl.h>
int main(void) {
    char buf[12];
    int fd;
    if (open("/tmp/host",O_RDONLY)!=-1) return 1;
    if (open("CNEW DATA A",O_RDONLY)>=0) return 2;
    fd=open("CNEW DATA A",O_RDWR|O_CREAT,0600);
    if (fd<3 || write(fd,"abc",3)!=3) return 3;
    if (lseek(fd,1,SEEK_SET)!=1 || write(fd,"X",1)!=1) return 4;
    if (fsync(fd)!=0 || close(fd)!=0 || read(fd,buf,1)!=-1) return 5;
    fd=open("CNEW DATA A",O_WRONLY|O_APPEND);
    if (fd<3 || lseek(fd,0,SEEK_SET)!=0 || write(fd,"!",1)!=1) return 6;
    if (read(fd,buf,1)!=-1 || close(fd)!=0) return 7;
    fd=open("CNEW DATA A",O_RDONLY);
    if (fd<3 || read(fd,buf,10)!=4 || memcmp(buf,"aXc!",4)) return 8;
    if (read(fd,buf,1)!=0 || write(fd,buf,1)!=-1) return 9;
    if (isatty(fd) || close(fd) || close(fd)!=-1) return 10;
    if (fileno(stdout)!=STDOUT_FILENO) return 11;
    puts("DESCRIPTORS OK");
    return 0;
}
