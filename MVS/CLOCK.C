/* Use the integer compiler to request the MVS clock. Return R15. */
int main(void) {
    /* Return the supervisor status to the job step. */
    return svc(11, 0, 0);
}
