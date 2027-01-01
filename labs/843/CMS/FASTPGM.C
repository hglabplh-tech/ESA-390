int main(void) {
    char msg[] = "Starting BLIP now";
    EXEC CICS SEND TEXT FROM(msg) LENGTH(17);
    EXEC CICS RETURN TRANSID("BLIP") IMMEDIATE;
}
