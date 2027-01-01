#include "dialogue.h"
#include <stdio.h>
#include <string.h>

static int fail(const char *why) {
    fprintf(stderr, "dialogue test failed: %s\n", why);
    return 1;
}

int main(void) {
    uint8_t garbage[104];
    char speaker[16];
    char text[80];
    int page = 99;
    memset(garbage, 0xC0, sizeof(garbage));
    garbage[6] = 200;
    garbage[7] = 200;
    int open = lantern_decode_dialogue(garbage, (int)sizeof(garbage), speaker, sizeof(speaker), text, sizeof(text), &page);
    if (open) return fail("garbage magic opened dialogue");
    if (speaker[0] != 0 || text[0] != 0) return fail("garbage left unterminated text");

    uint8_t block[104];
    memset(block, 0x80, sizeof(block));
    block[0] = 'L';
    block[1] = 'L';
    block[2] = 'T';
    block[3] = 'X';
    block[4] = 1;
    block[5] = 2;
    block[6] = 40;
    block[7] = 90;
    memcpy(block + 8, "KEEPER", 6);
    block[14] = 0xC0;
    memcpy(block + 24, "THE PATH IS LIT.", 16);
    block[40] = 0x01;
    open = lantern_decode_dialogue(block, (int)sizeof(block), speaker, sizeof(speaker), text, sizeof(text), &page);
    if (!open) return fail("valid block stayed closed");
    if (page != 2) return fail("page");
    if (strcmp(speaker, "KEEPER?????????") != 0) return fail(speaker);
    if (strlen(text) != 79 || strncmp(text, "THE PATH IS LIT.?", 17) != 0) return fail(text);
    if (speaker[15] != 0 || text[79] != 0) return fail("missing NUL");

    block[4] = 0;
    open = lantern_decode_dialogue(block, (int)sizeof(block), speaker, sizeof(speaker), text, sizeof(text), &page);
    if (open) return fail("closed box reported open");
    puts("dialogue decoder ok");
    return 0;
}
