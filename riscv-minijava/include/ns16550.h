/**
 * @file ns16550.h
 *
 * Contains structs, functions, and constants for the NS16550 UART.
 * (Trimmed to the definitions used by this kernel.)
 */
/* Embedded Xinu, Copyright (C) 2024.  All rights reserved. */

#ifndef _NS16550_H_
#define _NS16550_H_

/* bus gating register */
#define UART_BGR   0x200190cUL
#define UART_BGR_RESET_MASK (1 << 16)
#define UART_BGR_GATING_MASK (1 << 0)

/* divisor latch settings */
#define NS16550_BAUD_115200_DLH 0x0
#define NS16550_BAUD_115200_DLL 0xD

/* halt register bits */
#define NS16550_HALT_CHANGE_CONFIG (1 << 1)
#define NS16550_HALT_CONFIG_UPDATE (1 << 2)

/* Interrupt enable bits                                                */
#define NS16550_IER_ERBFI	(1<<0)  /**< Received data interrupt mask       */

/* FIFO control bits */
#define NS16550_FCR_FIFOE	(1<<0)  /**< Enable in and out hardware FIFOs   */
#define NS16550_FCR_RFIFOR	(1<<1)  /**< Reset receiver FIFO                */
#define NS16550_FCR_XFIFOR	(1<<2)  /**< Reset transmit FIFO                */
#define NS16550_FCR_TRIG0  0x00    /**< RCVR FIFO trigger level one char   */

/* Line control bits */
#define NS16550_LCR_DLAB	(1<<7)  /**< Divisor latch access bit           */
#define NS16550_LCR_8N1    0x03    /**< 8 bits, no parity, 1 stop          */

/* Modem control bits */
#define NS16550_MCR_DTR	(1<<0)  /**< Data terminal ready                */
#define NS16550_MCR_RTS	(1<<1)  /**< Request to send                    */

/* Line status bits */
#define NS16550_LSR_DR	(1<<0)  /**< Data ready                         */
#define NS16550_LSR_THRE	(1<<5)  /**< Transmit-hold-register empty       */

/* Alternative names for control and status registers                   */
#define dll buffer              /**< divisor latch low byte             */
#define dlh ier                 /**< divisor latch high byte            */
#define fcr iir                 /**< fifo control */

/**
 * Control and status registers for the 16550 UART.  This structure is
 * mapped directly to the base address for the CSR.
 * See D1_User_Manual, Section 9.2.5 (p.897)
 */
struct ns16550_csreg_t
{
    volatile unsigned int buffer;           /**< 0x00 receive buffer, transmit hold, divisor latch low      */
    volatile unsigned int ier;              /**< 0x04 interrupt enable, divisor latch high		    */
    volatile unsigned int iir;              /**< 0x08 interrupt identity, FIFO control			    */
    volatile unsigned int lcr;              /**< 0x0C line control					    */
    volatile unsigned int mcr;              /**< 0x10 modem control					    */
    volatile unsigned int lsr;              /**< 0x14 line status					    */
    volatile unsigned int msr;              /**< 0x18 modem status					    */
    volatile unsigned int scratch;          /**< 0x1c scratch						    */
    volatile unsigned int padding[0x21];    /**< 0x20 - 0xA0 unused registers				    */
    volatile unsigned int halt;             /**< 0xA4 halt register					    */
} typedef ns16550_csr_t;

#endif                          /* _NS16550_H_ */
