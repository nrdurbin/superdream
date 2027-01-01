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
void lantern_set_hide_rom_text(int hide);
int lantern_dialogue(char *speaker, int speaker_cap, char *text, int text_cap, int *page);
int lantern_drain_audio(int16_t *out, int frames);

#ifdef __cplusplus
}
#endif
