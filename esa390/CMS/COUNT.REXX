/* REXX - Sum the integers from one to the argument. */
parse arg n
sum = 0
do i = 1 to n
  sum = sum + i
end
say 'SUM =' sum
address cms 'QUERY USERID'
exit rc
