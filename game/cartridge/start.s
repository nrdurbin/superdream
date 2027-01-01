.syntax unified
.arm
.cpu arm7tdmi
.section .text.start
.global _start
_start:
    b start
    .space 0x9C
    .ascii "LANTERNLOOM "
    .ascii "LL01"
    .ascii "LT"
    .byte 0x96, 0, 0
    .space 7
    .byte 0
    .byte 0
    .space 2
start:
    ldr sp, =0x03007F00
    bl main
hang:
    b hang
