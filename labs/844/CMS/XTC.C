#include <string.h>
int main(void) {
    EXEC CICS SEND TEXT FROM(DFHCOMMAREA) LENGTH(8);
    EXEC CICS RETURN;
}
