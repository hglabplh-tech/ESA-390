;; Additional layout and control-flow checks. See LANGUAGE-LAB.md.
(ns esa390.language-edges-test
  (:require [clojure.test :refer :all]
            [esa390.cdevices :as devices]
            [esa390.cobol-test :as cobol])
  (:import [esa390.c GuestC Heap]))


(deftest ^{:doc "Check shared bytes, independent copies, self-references and element-scaled pointers."} c-layout
  ;; The guest stores a fullword in big-endian order. Byte 3 is the low byte.
  (doseq [[description source]
          [["Union byte overlay"
            "typedef union { int number; unsigned char bytes[4]; } Word;
             int main(void) {
               Word w; w.number=0; w.bytes[3]=42; return w.number-42;
             }"]
           ["Independent union copy"
            "union U {int a; char b[4];};
             int main(void) {
               union U u; union U v; u.a=42; v=u; u.a=5; return v.a-42;
             }"]
           ["Forward typedef and recursive link into an array"
            "typedef struct Node Node;
             struct Node { int id; Node *next; };
             int main(void) {
               Node nodes[3]; Node *p; p=nodes; p->next=p+2;
               p->next->id=42; return nodes[2].id-42;
             }"]
           ["Reversed addition, alignment and structure stride"
            "struct Pair { char code; int n; };
             int main(void) {
               struct Pair a[3]; struct Pair *p; p=1+a; p++; p->n=42;
               return sizeof(struct Pair)!=8 || p-a!=2 || a[2].n!=42;
             }"]
           ["Pointer to pointer"
            "int main(void) {
               int a[3]; int *p; int **pp; p=a; pp=&p;
               (*pp)++; **pp=42; return a[1]-42;
             }"]
           ["Postfix increment uses the old address"
            "int main(void) {
               int a[3]; int *p; p=a; *(p++)=42; return a[0]!=42 || p!=a+1;
             }"]
           ["Compound assignments"
            "int main(void) {
               int a[3]; int *p; p=a; p+=2; p-=1; *p=42; return a[1]-42;
             }"]
           ["Explicit byte arithmetic on generic storage"
            "int main(void) {
               unsigned char data[4]; void *raw; raw=data;
               *((unsigned char*)raw+2)=42; return data[2]-42;
             }"]]]
    (testing description
      (is (zero? (.run (GuestC. source) (Heap. 4096 65536) (devices/batch {} println)))))))


(deftest ^{:doc "Verify exact section and paragraph exit points including local jumps and empty paragraphs."} cobol-ranges
  (doseq [[expected body]
          [[["A" "B" "END"]
            "MAIN. PERFORM WORK. DISPLAY 'END'. STOP RUN.
             WORK SECTION. P1. DISPLAY 'A'. P2. DISPLAY 'B'.
             NEXT-SECTION SECTION. P3. DISPLAY 'BAD'."]
           [["END"]
            "MAIN. PERFORM EMPTY-PARA. DISPLAY 'END'. STOP RUN.
             EMPTY-PARA. NEXT-PARA. DISPLAY 'BAD'."]
           [["A" "B" "END"]
            "MAIN. PERFORM S1 THROUGH S2. DISPLAY 'END'. STOP RUN.
             S1 SECTION. P1. DISPLAY 'A'. S2 SECTION. P2. DISPLAY 'B'.
             S3 SECTION. P3. DISPLAY 'BAD'."]
           [["OK" "END"]
            "MAIN. PERFORM WORK. DISPLAY 'END'. STOP RUN.
             WORK SECTION. P1. GO TO P3. P2. DISPLAY 'BAD'.
             P3. DISPLAY 'OK'."]]]
    (is (= [0 expected]
           (cobol/run-source
            (str "IDENTIFICATION DIVISION. PROGRAM-ID. LAB. PROCEDURE DIVISION. " body) [])))))
