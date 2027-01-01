#include <string.h>
int main(void) {
    char MESSAGE[] = "HELLO VM";
    EXEC CICS SEND TEXT FROM(MESSAGE) LENGTH(8);
    EXEC CICS RETURN;
}
