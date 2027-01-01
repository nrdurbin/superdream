#include "markers.h"

static void add_hit(int *count, int *sx, int *sy, int x, int y) {
    *sx += x;
    *sy += y;
    (*count)++;
}

void lantern_scan_markers(const uint32_t *rgba, int width, int height, LanternMarkers *out) {
    out->found = 0;
    out->player_x = out->player_y = 0;
    out->npc_x = out->npc_y = 0;
    out->wisp_x = out->wisp_y = 0;
    if (!rgba || width != 240 || height != 160) return;

    int pc = 0, nc = 0, wc = 0;
    int psx = 0, psy = 0, nsx = 0, nsy = 0, wsx = 0, wsy = 0;
    for (int y = 0; y < 160; y++) {
        for (int x = 0; x < 240; x++) {
            uint32_t point = rgba[y * 240 + x];
            int cx = x - 120;
            int cy = y - 80;
            if ((point & 0xffffu) == 0xffffu) add_hit(&pc, &psx, &psy, cx, cy);
            else if ((point & 0xffffu) == 0x00ffu) add_hit(&nc, &nsx, &nsy, cx, cy);
            else if ((point & 0xffffu) == 0xff00u) add_hit(&wc, &wsx, &wsy, cx, cy);
        }
    }
    if (pc == 5 && nc == 5 && wc == 5) {
        out->found = 1;
        out->player_x = psx / 5;
        out->player_y = psy / 5;
        out->npc_x = nsx / 5;
        out->npc_y = nsy / 5;
        out->wisp_x = wsx / 5;
        out->wisp_y = wsy / 5;
    }
}
