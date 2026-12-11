/**
 * API for compiled minijava programs.
 * Used for compilers coursework.
 */

#include <xinu.h>

long _readint(void)
{
    int i = 0, c = 0;

    putc(c = getc());
    while (('\n' != c) && ('\r' != c) && (EOF != c))
    {
        if (('0' <= c) && ('9' >= c))
        {
            i = i * 10 + c - '0';
        }

        putc(c = getc());
    }
    printf("\r\n");
    if (EOF == c)
        return c;

    return i;
}

long _printint(int i)
{
    return printf("%d\r\n", i);
}

long _print(char *s)
{
    return printf("%s", s);
}

long _println(void)
{
    return printf("\r\n");
}

int *_new(int n, int init)
{
    int size = (n + 1) * WORDSIZE;
    int *p = (int *)alloc(size);
    zero(p, size);
    p[0] = init;
    return p + 1;
}

void _BADPTR(void)
{
    panic("FATAL ERROR: Null Pointer Exception!\r\n");
}

void _BADSUB(void)
{
    panic("FATAL ERROR: Index Out Of Bounds Exception!\r\n");
}
