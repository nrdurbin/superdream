#pragma once
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

// Decode one 104-byte dialogue block. Always writes NUL-terminated ASCII into
// speaker and text. Returns 1 only when the block is ready and the box is open.
int lantern_decode_dialogue(
    const uint8_t *block,
    int block_len,
    char *speaker,
    int speaker_cap,
    char *text,
    int text_cap,
    int *page
);

#ifdef __cplusplus
}
#endif
