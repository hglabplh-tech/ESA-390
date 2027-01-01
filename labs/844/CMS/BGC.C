#include <string.h>
int main(void) {
    char AREA[] = "........";
    EXEC CICS RETRIEVE INTO(AREA) LENGTH(8);
    EXEC CICS SEND TEXT FROM(AREA) LENGTH(8);
    EXEC CICS RETURN;
}
