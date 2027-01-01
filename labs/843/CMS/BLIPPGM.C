int main(void) {
    char msg[] = "BLIP - Hello from CICS on ESA/390";
    EXEC CICS SEND TEXT FROM(msg) LENGTH(33);
    EXEC CICS RETURN;
}
