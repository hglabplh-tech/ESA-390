; The public interface exposes a procedure and a syntax binding.
(define-structure vm-workshop
  (export add-two (twice :syntax))
  (open scheme)
  (files math))
