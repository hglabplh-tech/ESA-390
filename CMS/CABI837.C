/* C90-837.md - explicit assembler binding and forward data relocation */
#include <stdio.h>
extern int ADD837(int,int);
extern int value;
int *p=&value;
struct private_tag {int count;};
int main(void){
    int result=ADD837(*p,2);
    printf("%d\n",result);
    return result!=42;
}
