#include "GameDriver.h"
#include "GameRead.h"
#include "markers.h"
#include <stdio.h>
#include <string.h>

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

static int run_frames(int count, int keys) {
    for (int i = 0; i < count; i++) gameStep(keys);
    LanternMarkers markers;
    lantern_scan_markers(gameVideo(), gameWidth(), gameHeight(), &markers);
    return markers.found;
}

int main(int argc, char **argv) {
    if (argc < 3) {
        fprintf(stderr, "usage: %s rom.gba out-prefix\n", argv[0]);
        return 2;
    }
    if (gameBoot(argv[1], "/tmp/lantern-loom.sav") <= 0) {
        fprintf(stderr, "boot failed\n");
        return 1;
    }
    char path[512];
    if (!run_frames(80, 0)) {
        fprintf(stderr, "markers missing on the idle overworld\n");
        return 1;
    }
    LanternMarkers idle;
    lantern_scan_markers(gameVideo(), gameWidth(), gameHeight(), &idle);
    snprintf(path, sizeof(path), "%s_idle.ppm", argv[2]);
    write_ppm(path, gameVideo(), gameWidth(), gameHeight());

    if (!run_frames(70, 16)) {
        fprintf(stderr, "markers missing after walking right\n");
        return 1;
    }
    LanternMarkers walked;
    lantern_scan_markers(gameVideo(), gameWidth(), gameHeight(), &walked);
    snprintf(path, sizeof(path), "%s_walk.ppm", argv[2]);
    write_ppm(path, gameVideo(), gameWidth(), gameHeight());

    /* Walk back toward the keeper and open the text box. */
    run_frames(90, 32);
    run_frames(50, 64);
    run_frames(12, 32);
    gameStep(1);
    run_frames(8, 0);
    {
        const uint32_t *v = gameVideo();
        int white = 0;
        for (int y = 118; y < 154; y++)
            for (int x = 8; x < 232; x++) {
                uint32_t p = v[y * 240 + x];
                if ((p & 255) > 240 && ((p >> 8) & 255) > 240 && ((p >> 16) & 255) > 240) white++;
            }
        if (white < 20) {
            fprintf(stderr, "text box missing\n");
            gameClose();
            return 1;
        }
    }
    snprintf(path, sizeof(path), "%s_talk.ppm", argv[2]);
    write_ppm(path, gameVideo(), gameWidth(), gameHeight());
    {
        uint8_t block[104];
        if (!gameReadCopy(GameWorkRAM, 0x3F100, block, sizeof(block)) ||
            block[0] != 'L' || block[4] != 1 ||
            memcmp(block + 8, "KEEPER", 6) != 0 ||
            memcmp(block + 24, "THE PATH IS LIT.", 16) != 0) {
            fprintf(stderr, "published dialogue missing\n");
            gameClose();
            return 1;
        }
        printf("dialogue %s: %s\n", block + 8, block + 24);
    }

    printf("idle player=(%d,%d) npc=(%d,%d) wisp=(%d,%d)\n",
           idle.player_x, idle.player_y, idle.npc_x, idle.npc_y, idle.wisp_x, idle.wisp_y);
    printf("walk player=(%d,%d) wisp=(%d,%d)\n", walked.player_x, walked.player_y, walked.wisp_x, walked.wisp_y);
    int moved = walked.player_x > idle.player_x;
    int wisp_moved = walked.wisp_x != idle.wisp_x || walked.wisp_y != idle.wisp_y;
    gameClose();
    return (moved && wisp_moved) ? 0 : 1;
}
