//CVAR837 JOB
//C EXEC PGM=CC
//SYSIN DD *
/* C90-837.md - automatic state and nonlocal return */
#include <stdarg.h>
#include <setjmp.h>
#include <ctype.h>
#include <stdio.h>
jmp_buf env;
struct item { int n; int values[2]; };
int sum(int n, ...) {
    va_list ap;
    int i, total=0;
    va_start(ap,n);
    for(i=0;i<n;++i)total+=va_arg(ap,int);
    va_end(ap);
    return total;
}
double first(int n, ...) {
    va_list list;
    double d;
    va_start(list,n);
    d=va_arg(list,double);
    va_end(list);
    return d;
}
int step(void){static int count=0;return ++count;}
void stop(void){longjmp(env,0);}
int main(void){
    struct item data[2]={{2,{12,30}},{1,{6}}};
    typedef int result_t;
    result_t rc;
    rc=setjmp(env);
    if(!rc)stop();
    if(rc!=1||data[1].values[1]!=0)return 1;
    if(step()!=1||step()!=2)return 2;
    if(!isdigit('7')||toupper('a')!='A')return 3;
    if(first(1,1.25f)!=1.25)return 4;
    printf("%d\n",sum(2,data[0].values[0],data[0].values[1]));
    return 0;
}
/*
//GO EXEC PGM=CRUN
