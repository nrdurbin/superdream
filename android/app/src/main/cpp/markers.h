#pragma once
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

// Five-pixel reserved-color crosses on the 240x160 framebuffer.
// Coordinates are pixels relative to the screen center (120, 80).
typedef struct {
    int found;
    int player_x, player_y;
    int npc_x, npc_y;
    int wisp_x, wisp_y;
} LanternMarkers;

void lantern_scan_markers(const uint32_t *rgba, int width, int height, LanternMarkers *out);

#ifdef __cplusplus
}
#endif
