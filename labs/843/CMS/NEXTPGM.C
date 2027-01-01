int main(void) {
    char msg[] = "Press ENTER again for BLIP";
    EXEC CICS SEND TEXT FROM(msg) LENGTH(26);
    EXEC CICS RETURN TRANSID("BLIP");
}
