#include <xinu.h>
#include <ns16550.h>

volatile ns16550_csr_t *uart = (ns16550_csr_t *)UART_BASE;

void io_init(void)
{
    /* setup hardware */
    volatile unsigned int *pb_cfg_1 = (volatile unsigned int *)GPIO_PBCFG1;
    volatile unsigned int *bgr = (volatile unsigned int *)UART_BGR;

    /* system level UART gating */
    *bgr |= (UART_BGR_RESET_MASK << BGR_UART0_NUM);     /* deassert reset for UART n */
    *bgr |= (UART_BGR_GATING_MASK << BGR_UART0_NUM);    /* enable bus clock for UART n */

    *pb_cfg_1 &= GPIO_UART0_ENABLE;

    /* enable FIFO, clean and set interrupt trigger level */
    uart->fcr = NS16550_FCR_RFIFOR | NS16550_FCR_XFIFOR;
    uart->fcr = NS16550_FCR_FIFOE | NS16550_FCR_TRIG0;

    /* halt TX */
    uart->halt = NS16550_HALT_CHANGE_CONFIG;

    /* program divisor latch */
    uart->lcr = NS16550_LCR_DLAB;
    uart->dlh = NS16550_BAUD_115200_DLH;
    uart->dll = NS16550_BAUD_115200_DLL;

    uart->halt |= NS16550_HALT_CONFIG_UPDATE;

    /* return to 8N1 */
    uart->lcr = NS16550_LCR_8N1;

    /* release TX */
    uart->halt = NULL;

    /* set modem control */
    uart->mcr = NS16550_MCR_DTR | NS16550_MCR_RTS;

    uart->ier = NS16550_IER_ERBFI;
}

int fputc(char c, int _)
{
    return putc(c);
}

int putc(char c)
{

    /* spin until hardware is ready to send */
    while ((uart->lsr & NS16550_LSR_THRE) != NS16550_LSR_THRE)
    {
    }

    /* send character */
    uart->buffer = c;
    return c;
}

int getc(void)
{

    /* spin until hardware ready */
    while (!(uart->lsr & NS16550_LSR_DR))
    {
    }

    /* read hardware */
    return uart->buffer;
}
