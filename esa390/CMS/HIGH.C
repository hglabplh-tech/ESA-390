/* C-DEVICES.md: requires more than 16 MiB of configured storage. */
#include <esa390.h>
#include <stdlib.h>
#include <stdio.h>
#include <string.h>
#pragma amode(31)
#pragma rmode(any)
#pragma heap(above)
struct Pair { int first; int second; };
int marker;
int sum(struct Pair *p)
{
    return p->first + p->second;
}
int main(void)
{
    char *low;
    int *high;
    struct Pair pair;
    char line[80];
    int value;
    /* Keep this block addressable in 24-bit mode. */
    low = malloc24(64);
    high = calloc(1024,sizeof(int));
    if (!low || !high) return 4;
    if ((int)low >= 0x1000000 || (int)high < 0x1000000) return 8;
    if ((int)&marker < 0x1000000 || high[31] != 0) return 9;
    memset(low,'A',63);
    low[63] = 0;
    pair.first = 19;
    pair.second = 23;
    high[31] = sum(&pair);
    high = realloc(high,8192);
    if (!high) return 10;
    sprintf(line,"Result=%d",high[31]);
    if (sscanf(line,"Result=%d",&value)!=1 || value!=42) return 12;
    printf("%s %d\n",line,strlen(low));
    free(low);
    free(high);
    return 0;
}
