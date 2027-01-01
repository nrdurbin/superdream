#include "GameDriver.h"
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
