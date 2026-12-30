; An ordinary procedure.
(define (add-two x) (+ x 2))

; A hygienic macro evaluates its argument just once.
(define-syntax twice
  (syntax-rules ()
    ((_ expression)
     (let ((value expression)) (+ value value)))))
