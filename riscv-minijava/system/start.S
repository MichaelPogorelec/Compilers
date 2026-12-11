.section .init
.globl _start

.func _start

_start:
  // map stack to top of RAM
  li sp, 0xFFFFFFFF

  // enter C-land
  call init
  .endfunc
