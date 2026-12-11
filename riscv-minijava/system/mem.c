#include <xinu.h>

// start heap at bottom edge of unused RAM
extern char _end;
unsigned long heap = ((unsigned long)&_end);

int *alloc(int size)
{
    int *p = (int *)heap;
    heap += size;
    return p;
}

void zero(int *p, int size)
{
    for (int i = 0; i < size / WORDSIZE; i++)
        p[i] = 0;
}

void panic(char *s)
{
    printf("%s", s);
    while (1)
        ;;
}
