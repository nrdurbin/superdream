#include "GameDriver.h"
#include "markers.h"
#include <stdio.h>
#include <stdlib.h>

static void write_ppm(const char *path, const uint32_t *px, int w, int h) {
    FILE *f = fopen(path, "wb");
    if (!f) return;
    fprintf(f, "P6\n%d %d\n255\n", w, h);
    for (int i = 0; i < w * h; i++) {
        uint32_t c = px[i];
        unsigned char rgb[3] = {
            (unsigned char)(c & 255),
            (unsigned char)((c >> 8) & 255),
            (unsigned char)((c >> 16) & 255)
        };
        fwrite(rgb, 1, 3, f);
    }
    fclose(f);
}

int main(int argc, char **argv) {
    if (argc < 3) {
        fprintf(stderr, "usage: %s rom.gba screenshot.ppm\n", argv[0]);
        return 2;
    }
    int state = gameBoot(argv[1], "/tmp/sunseed-headless.sav");
    if (state <= 0) {
        fprintf(stderr, "boot failed\n");
        return 1;
    }
    printf("booted %dx%d rate=%.4f state=%d\n", gameWidth(), gameHeight(), gameRate(), state);
    GameReadPort port;
    uint32_t first = 0, last = 0;
    unsigned long nonzero = 0;
    LanternMarkers markers = {0};
    for (int i = 0; i < 180; i++) {
        int keys = (i > 40 && i < 80) ? 16 : 0;
        gameStep(keys);
        if (!gameReadPort(&port)) return 1;
        if (i == 0) first = port.frame;
        last = port.frame;
        if (i == 179) {
            const uint32_t *video = gameVideo();
            for (int p = 0; p < gameWidth() * gameHeight(); p++)
                if (video[p] & 0x00ffffffu) nonzero++;
            lantern_scan_markers(video, gameWidth(), gameHeight(), &markers);
            write_ppm(argv[2], video, gameWidth(), gameHeight());
        }
        float left[800], right[800];
        gameAudio(left, right, 800);
    }
    printf("frames first=%u last=%u advanced=%u nonzero=%lu markers=%d bee=(%d,%d) flower=(%d,%d)\n",
           first, last, last - first, nonzero, markers.found,
           markers.bee_x, markers.bee_y, markers.flower_x, markers.flower_y);
    gameClose();
    return (last > first && nonzero > 1000 && markers.found) ? 0 : 1;
}
