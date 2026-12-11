#ifndef __SYS_H_
#define __SYS_H_

// word size from mj compiler
#define WORDSIZE (4)

// nezha uart
#define UART_BASE (0x02500000UL)

// gpio related options
#define GPIO_BASE 0x2000000
#define GPIO_UART0_ENABLE 0xFFFFFF66
#define GPIO_PBCFG1 (GPIO_BASE + 0x34)

// gating control
#define BGR_UART0_NUM (0)

#endif
