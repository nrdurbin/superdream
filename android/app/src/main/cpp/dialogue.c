#include "dialogue.h"

static void write_ascii(char *dst, int cap, const uint8_t *src, int len) {
    if (!dst || cap <= 0) return;
    if (len < 0) len = 0;
    if (len > cap - 1) len = cap - 1;
    for (int i = 0; i < len; i++) {
        uint8_t c = src[i];
        dst[i] = (c >= 0x20 && c <= 0x7e) ? (char)c : '?';
    }
    dst[len] = 0;
}

int lantern_decode_dialogue(
    const uint8_t *block,
    int block_len,
    char *speaker,
    int speaker_cap,
    char *text,
    int text_cap,
    int *page
) {
    if (speaker && speaker_cap > 0) speaker[0] = 0;
    if (text && text_cap > 0) text[0] = 0;
    if (page) *page = 0;
    if (!block || block_len < 104) return 0;
    if (block[0] != 'L' || block[1] != 'L' || block[2] != 'T' || block[3] != 'X') return 0;
    int speaker_len = block[6];
    int text_len = block[7];
    if (speaker_len > 15) speaker_len = 15;
    if (text_len > 79) text_len = 79;
    write_ascii(speaker, speaker_cap, block + 8, speaker_len);
    write_ascii(text, text_cap, block + 24, text_len);
    if (page) *page = block[5];
    return block[4] ? 1 : 0;
}
