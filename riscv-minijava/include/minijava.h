#ifndef __MJ_H_
#define __MJ_H_

// Read an integer off the console
long _readint(void);

// Print an integer `i` + newline to console
long _printint(int i);

// Print a given string to console
long _print(char *s);

// Print a newline to console
long _println(void);

// Allocate new memory
//
//  n: size of mem block
//  init: accounting value (e.g. method vtable, array bound)
//
// Requires:
// - allocate (n + 1) * 4 space
// - zero new mem
// - place init at p[0] and return p[1]
int *_new(int n, int init);

// Bad pointer error
//
// Requires:
// - Print error message
// - Crash the program
void _BADPTR(void);

// Out of bounds error
//
// Requires:
// - Print error message
// - Crash the program
void _BADSUB(void);

#endif
