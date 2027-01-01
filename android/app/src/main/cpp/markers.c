#include "markers.h"

void lantern_scan_markers(const uint32_t *rgba, int width, int height, LanternMarkers *out) {
    out->found = 0;
    out->bee_x = out->bee_y = out->flower_x = out->flower_y = 0;
    out->bee_pixels = out->flower_pixels = 0;
    if (!rgba || width != 240 || height != 160) return;

    int bees = 0, flowers = 0;
    int bsx = 0, bsy = 0, fsx = 0, fsy = 0;
    for (int y = -37; y <= 37; y++) {
        int row = (80 + y) * 240 + 120;
        for (int x = -45; x <= 45; x++) {
            uint32_t point = rgba[row + x];
            if ((point & 0xffffu) == 0xffffu) {
                bsx += x;
                bsy += y;
                bees++;
            } else if ((point & 0xffffu) == 0x00ffu) {
                fsx += x;
                fsy += y;
                flowers++;
            }
        }
    }
    out->bee_pixels = bees;
    out->flower_pixels = flowers;
    if (bees == 5 && flowers == 5) {
        out->found = 1;
        out->bee_x = bsx / 5;
        out->bee_y = bsy / 5;
        out->flower_x = fsx / 5;
        out->flower_y = fsy / 5;
    }
}
