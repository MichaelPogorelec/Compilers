##########################################################################
#                                                                        #
#  Usage:                                                                #
#    make        # build xinu.boot (u-boot kernel image)                 #
#    make indent # reformat all C sources and headers                    #
#    make clean  # remove all build artifacts                            #
#                                                                        #
##########################################################################

CROSS ?= riscv64-linux-gnu-

CC      := $(CROSS)gcc
LD      := $(CROSS)ld
OBJCOPY := $(CROSS)objcopy

C_SRCS := $(wildcard system/*.c)
S_SRCS := system/start.S program.S
OBJS   := $(S_SRCS:.S=.o) $(C_SRCS:.c=.o)
DEPS   := $(OBJS:.o=.d)

DEPFLAGS := -MMD -MP
CFLAGS   := -march=rv64g -mstrict-align -mcmodel=medany \
            -ffreestanding -nostdinc -fno-builtin -fno-pic \
            -fno-stack-protector -fno-common -fno-strict-aliasing -fwrapv \
            -ffunction-sections -Os -g -Wall \
            -D_XINU_PLATFORM_RISCV_NEZHA_ \
            -Iinclude
ASFLAGS  := -march=rv64g -Iinclude

# Settings to define the "proper" indentation style of Xinu
INDENT       := indent
INDENT_TYPES := -T ns16550_csr_t
INDENT_ARGS  := -npro -kr -bl -blf -bls -bli0 -nce -ncs -nlps -l100 -lc100 -nut
INDENT_FILES := $(C_SRCS) $(wildcard include/*.h)

LDSCRIPT := compile/ld.script
LDFLAGS := -T$(LDSCRIPT) --gc-sections --static

UBOOTOPTS := -A riscv -O u-boot -T kernel -a 0x42000000 \
             -C none -e 0x42000000 -n Xinu

$(VERBOSE).SILENT:

.PHONY: all clean indent

all: xinu.boot

xinu.elf: $(OBJS) lib/libxc.a $(LDSCRIPT)
	$(LD) -o $@ $(LDFLAGS) $(OBJS) lib/libxc.a

xinu.bin: xinu.elf
	$(OBJCOPY) -O binary $< $@

xinu.boot: xinu.bin
	mkimage $(UBOOTOPTS) -d $< $@

%.o: %.c
	@echo "  CC      $@"
	$(CC) $(CFLAGS) $(DEPFLAGS) -c -o $@ $<

%.o: %.S
	@echo "  AS      $@"
	$(CC) $(ASFLAGS) $(DEPFLAGS) -c -o $@ $<

clean:
	rm -f $(OBJS) $(DEPS) xinu.elf xinu.bin xinu.boot

indent:
	@echo "  INDENT  sources"
	$(INDENT) $(INDENT_ARGS) $(INDENT_TYPES) $(INDENT_FILES)
	rm -f $(INDENT_FILES:%=%~)

-include $(DEPS)
