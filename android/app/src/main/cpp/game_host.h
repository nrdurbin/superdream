#pragma once
#include "markers.h"
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

int lantern_boot(const char *rom, const char *save);
void lantern_close(void);
void lantern_step(int buttons);
const uint32_t *lantern_video(void);
int lantern_width(void);
int lantern_height(void);
double lantern_rate(void);
int lantern_frame(void);
void lantern_markers(LanternMarkers *out);
int lantern_drain_audio(int16_t *out, int frames);

#ifdef __cplusplus
}
#endif
