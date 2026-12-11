#include <xinu.h>

int main(void);

int xmain(void)
{

    printf("=== Running MiniJava Program ===\r\n");

    // call minijava program
    main();

    printf("\n=== End of Program ===\r\n");

    while (1)
        ;;
}
