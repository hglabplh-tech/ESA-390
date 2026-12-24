/* Assembler -> C: two signed fullwords copied by the SVC 254 bridge.
 * Neither a guest assembler address nor a host address enters C.
 * main returns signed R15 to the calling assembler without ending its job.
 */
int main(int left, int right) {
    /* The assembler caller supplies two fullwords, not argv. */
    return left + right;
}
