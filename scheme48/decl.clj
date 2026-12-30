;; C90-837.md
;; Focused regression for the declaration changes.
(import '(esa390.c GuestC Heap Streams$Device))
(let [driver (reify Streams$Device (transfer [_ _ _ _] (byte-array 0)))
      cancel (reify java.util.function.BooleanSupplier (getAsBoolean [_] false))
      src "extern int a,b; int a; int b; extern long one(void),two(long);
           extern int report(const char *,...);
           static long status; static long status;
           long one(void){return 1;} long two(long n){return n+n;}
           int main(void){
             extern long one(void);
             union {unsigned long i; unsigned char c[4];} b={0x01020304};
             status=two(one());return b.c[0]!=1 || b.c[3]!=4 || status!=2;
           }"]
  (assert (zero? (.run (GuestC. src) (Heap. 4096 1048576) driver cancel)))
  (doseq [s ["extern int f(...);" "extern int f(int,...);extern int f(int);"
             "static int a=1;static int a=2;" "int f(int x,...){return x;} int f(int);"
             "extern int f(int);extern long f(int);"]]
    (println "reject" s) (assert (try (GuestC/object "INVALID" s) false (catch IllegalArgumentException _ true))))
  (println "Grouped declarations, union layout, block prototype and five rejection cases passed"))
