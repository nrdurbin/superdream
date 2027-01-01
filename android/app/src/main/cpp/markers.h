#pragma once
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

// Same 5-pixel reserved-color scan Grove uses on the 240x160 framebuffer.
// Coordinates are pixels relative to the screen center (120, 80).
typedef struct {
    int found;
    int bee_x, bee_y;
    int flower_x, flower_y;
    int bee_pixels, flower_pixels;
} LanternMarkers;

void lantern_scan_markers(const uint32_t *rgba, int width, int height, LanternMarkers *out);

#ifdef __cplusplus
}
#endif
