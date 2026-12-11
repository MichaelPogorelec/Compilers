#ifndef __STD_H_
#define __STD_H_

// Constants

#define EOF (-1)
#define NULL (0x0)

// IO APIs

void io_init(void);

// fputc required by libxc
// wraps putc
int fputc(char, int);

// IO primitives
int putc(char c);
int getc(void);

// forward declare from libxc
int printf(const char *, ...);

// System APIs

// simple heap allocator
int *alloc(int size);

// zero out memory range
void zero(int *p, int size);

// error + crash
void panic(char *);

// main function
int xmain(void);

#endif
