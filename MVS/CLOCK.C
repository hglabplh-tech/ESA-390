/* Use the integer compiler to request the MVS clock. Return R15. */
int main(void) {
    return svc(11, 0, 0);
}
