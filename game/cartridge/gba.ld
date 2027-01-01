ENTRY(_start)
SECTIONS
{
  . = 0x08000000;
  .text : {
    *(.text.start)
    *(.text*)
    *(.rodata*)
  }
  .data : { *(.data*) }
  . = 0x02000000;
  .bss (NOLOAD) : { *(.bss*) *(COMMON) }
  /DISCARD/ : { *(.ARM.exidx*) *(.ARM.extab*) *(.comment) }
}
