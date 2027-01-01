#include "GameDriver.h"
#include "GameRead.h"
#include "markers.h"
#include <string.h>

static LanternMarkers g_markers;

int lantern_boot(const char *rom, const char *save) {
    memset(&g_markers, 0, sizeof(g_markers));
    return gameBoot(rom, save);
}

void lantern_close(void) {
    gameClose();
    memset(&g_markers, 0, sizeof(g_markers));
}

void lantern_step(int buttons) {
    gameStep(buttons);
    lantern_scan_markers(gameVideo(), gameWidth(), gameHeight(), &g_markers);
}

const uint32_t *lantern_video(void) { return gameVideo(); }
int lantern_width(void) { return gameWidth(); }
int lantern_height(void) { return gameHeight(); }
double lantern_rate(void) { return gameRate(); }

int lantern_frame(void) {
    GameReadPort port;
    return gameReadPort(&port) ? (int)port.frame : 0;
}

void lantern_markers(LanternMarkers *out) { *out = g_markers; }

void lantern_set_hide_rom_text(int hide) {
    if (!core) return;
    core->busWrite8(core, 0x0203F000, hide ? 1 : 0);
}

int lantern_dialogue(char *speaker, int speaker_cap, char *text, int text_cap, int *page) {
    uint8_t block[104];
    if (!gameReadCopy(GameWorkRAM, 0x3F100, block, sizeof(block))) return 0;
    if (block[0] != 'L' || block[1] != 'L' || block[2] != 'T' || block[3] != 'X') return 0;
    int speaker_len = block[6];
    int text_len = block[7];
    if (speaker_len > 15) speaker_len = 15;
    if (text_len > 79) text_len = 79;
    if (speaker && speaker_cap > 0) {
        int n = speaker_len < speaker_cap - 1 ? speaker_len : speaker_cap - 1;
        memcpy(speaker, block + 8, (size_t)n);
        speaker[n] = 0;
    }
    if (text && text_cap > 0) {
        int n = text_len < text_cap - 1 ? text_len : text_cap - 1;
        memcpy(text, block + 24, (size_t)n);
        text[n] = 0;
    }
    if (page) *page = block[5];
    return block[4] ? 1 : 0;
}

// Drain resampled audio as interleaved stereo int16 at 48 kHz.
int lantern_drain_audio(int16_t *out, int frames) {
    float left[1024];
    float right[1024];
    int written = 0;
    while (frames > 0) {
        int chunk = frames > 1024 ? 1024 : frames;
        gameAudio(left, right, (uint32_t)chunk);
        for (int i = 0; i < chunk; i++) {
            float l = left[i], r = right[i];
            if (l > 1.f) l = 1.f;
            if (l < -1.f) l = -1.f;
            if (r > 1.f) r = 1.f;
            if (r < -1.f) r = -1.f;
            out[written * 2] = (int16_t)(l * 32767.f);
            out[written * 2 + 1] = (int16_t)(r * 32767.f);
            written++;
        }
        frames -= chunk;
    }
    return written;
}
