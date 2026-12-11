RISC-V Xinu/MiniJava Playground
===============================
This is a minimal, pre-compiled implementation of the Embedded Xinu
operating system RISC-V port suitable as a testbed for compiled
MiniJava programs.

To use this playground:
1) Place the output of your MiniJava compiler in this top-level directory in
   file "program.S".
2) Run 'make'
   - If your compiler output is correct, it should compile without errors.
3) Run 'riscv-console' to check out a RISC-V backend machine, upload your
   compiled program, and run it.

To exit from riscv-console, type Ctrl+space (the 'control' key at the same
time as the space bar) followed by 'q' and enter, for 'quit'.

This playground also provides a 'xinu-grade.exp' Expect script for automating
remote target Xinu testing.  ('Expect' is an arcane scripting language for
automating interactions.)  Run 'xinu-grade.exp testin.txt testout.txt'
in the directory with your compiled kernel, and it will automate loading
the test program onto the backend, piping 'testin.txt' as input to the
testcase, and logging the output in 'testout.txt'.
