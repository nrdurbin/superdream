/* Original Lantern & Loom overworld slice. MIT. */
void *memcpy(void *dst, const void *src, unsigned n) {
    unsigned char *d = dst;
    const unsigned char *s = src;
    while (n--) *d++ = *s++;
    return dst;
}
void *memset(void *dst, int value, unsigned n) {
    unsigned char *d = dst;
    while (n--) *d++ = (unsigned char)value;
    return dst;
}

typedef unsigned char u8;
typedef unsigned short u16;
typedef unsigned int u32;

#define REG(a) (*(volatile u16 *)(a))
#define DISPCNT REG(0x04000000)
#define VCOUNT REG(0x04000006)
#define KEYINPUT REG(0x04000130)
#define BG_PAL ((volatile u16 *)0x05000000)
#define OBJ_PAL ((volatile u16 *)0x05000200)
#define VRAM ((volatile u16 *)0x06000000)
#define OBJ_VRAM ((volatile u16 *)0x06014000)
#define OAM ((volatile u16 *)0x07000000)

extern const u16 bg_pixels[240 * 160];
extern const u16 obj_palette[256];
extern const u8 obj_tiles[16384];
extern const u8 solid_map[15 * 10];

enum { TILE_PLAYER = 0, TILE_NPC = 8, TILE_WISP = 16, TILE_MARK = 32 };

static u16 shadow[240 * 160];
static int px, py, wx, wy, facing, talk, wisp_t, wisp_dir;
static int old_px, old_py, old_wx, old_wy, old_talk;

/* Host protocol in unused EWRAM. 0x0203F000 is the zoom/hide flag.
   0x0203F100 publishes the current dialogue for the Android overlay. */
#define HOST_FLAGS ((volatile u8 *)0x0203F000)
#define DIALOGUE ((volatile u8 *)0x0203F100)

static void publish_dialogue(void) {
    const char *speaker = talk ? "KEEPER" : "";
    const char *text = talk ? "THE PATH IS LIT." : "";
    DIALOGUE[0] = 'L';
    DIALOGUE[1] = 'L';
    DIALOGUE[2] = 'T';
    DIALOGUE[3] = 'X';
    DIALOGUE[4] = talk ? 1 : 0;
    DIALOGUE[5] = 0;
    int i = 0;
    while (speaker[i] && i < 15) {
        DIALOGUE[8 + i] = (u8)speaker[i];
        i++;
    }
    DIALOGUE[6] = (u8)i;
    DIALOGUE[8 + i] = 0;
    i = 0;
    while (text[i] && i < 79) {
        DIALOGUE[24 + i] = (u8)text[i];
        i++;
    }
    DIALOGUE[7] = (u8)i;
    DIALOGUE[24 + i] = 0;
}

static void wait_vblank(void) {
    while (VCOUNT >= 160) {}
    while (VCOUNT < 160) {}
}

static void copy16(volatile u16 *dst, const u16 *src, int count) {
    for (int i = 0; i < count; i++) dst[i] = src[i];
}

static void plot(int x, int y, u16 color);

static void blit(int x, int y, int tile, int size) {
    const u8 *src = obj_tiles + tile * 32;
    for (int row = 0; row < size; row++) {
        for (int col = 0; col < size; col++) {
            u8 index = src[row * size + col];
            if (index) plot(x + col, y + row, obj_palette[index]);
        }
    }
}

static void cross(int x, int y, u16 color) {
    plot(x + 2, y, color);
    plot(x + 1, y + 1, color);
    plot(x + 2, y + 1, color);
    plot(x + 3, y + 1, color);
    plot(x + 2, y + 2, color);
}

static int blocked(int x, int y) {
    if (x < 4 || y < 8 || x > 220 || y > 140) return 1;
    int cx = x >> 4;
    int cy = y >> 4;
    if (cx < 0 || cy < 0 || cx > 14 || cy > 9) return 1;
    return solid_map[cy * 15 + cx];
}

static void restore_bg(void) {
    copy16(VRAM, shadow, 240 * 160);
}

static void restore_rect(int x, int y, int w, int h) {
    for (int j = 0; j < h; j++) {
        int yy = y + j;
        if ((u32)yy >= 160) continue;
        for (int i = 0; i < w; i++) {
            int xx = x + i;
            if ((u32)xx < 240) VRAM[yy * 240 + xx] = shadow[yy * 240 + xx];
        }
    }
}

static void plot(int x, int y, u16 color) {
    if ((u32)x < 240 && (u32)y < 160) VRAM[y * 240 + x] = color;
}

static void fill_rect(int x, int y, int w, int h, u16 color) {
    for (int j = 0; j < h; j++)
        for (int i = 0; i < w; i++)
            plot(x + i, y + j, color);
}

static const u8 *glyph(char c) {
    static const u8 blank[7] = {0, 0, 0, 0, 0, 0, 0};
    static const u8 letters[][7] = {
        {14, 17, 17, 31, 17, 17, 17}, /* A */
        {30, 17, 17, 30, 17, 17, 30},
        {14, 17, 16, 16, 16, 17, 14},
        {30, 17, 17, 17, 17, 17, 30},
        {31, 16, 16, 30, 16, 16, 31},
        {31, 16, 16, 30, 16, 16, 16},
        {14, 17, 16, 23, 17, 17, 14},
        {17, 17, 17, 31, 17, 17, 17},
        {14, 4, 4, 4, 4, 4, 14},
        {1, 1, 1, 1, 17, 17, 14},
        {17, 18, 20, 24, 20, 18, 17},
        {16, 16, 16, 16, 16, 16, 31},
        {17, 27, 21, 21, 17, 17, 17},
        {17, 25, 21, 19, 17, 17, 17},
        {14, 17, 17, 17, 17, 17, 14},
        {30, 17, 17, 30, 16, 16, 16},
        {14, 17, 17, 17, 21, 18, 13},
        {30, 17, 17, 30, 20, 18, 17},
        {15, 16, 16, 14, 1, 1, 30},
        {31, 4, 4, 4, 4, 4, 4},
        {17, 17, 17, 17, 17, 17, 14},
        {17, 17, 17, 17, 17, 10, 4},
        {17, 17, 17, 21, 21, 21, 10},
        {17, 17, 10, 4, 10, 17, 17},
        {17, 17, 10, 4, 4, 4, 4},
        {31, 1, 2, 4, 8, 16, 31},
    };
    if (c >= 'A' && c <= 'Z') return letters[c - 'A'];
    if (c == '.') {
        static const u8 dot[7] = {0, 0, 0, 0, 0, 12, 12};
        return dot;
    }
    return blank;
}

static void draw_text(int x, int y, const char *text) {
    for (int n = 0; text[n]; n++) {
        const u8 *g = glyph(text[n]);
        for (int row = 0; row < 7; row++)
            for (int col = 0; col < 5; col++)
                if (g[row] & (16 >> col))
                    plot(x + n * 6 + col, y + row, 0x7FFF);
        if (n > 36) break;
    }
}

static void show_talk(void) {
    fill_rect(8, 118, 224, 36, 0x18C6);
    fill_rect(10, 120, 220, 32, 0x2D6B);
    draw_text(16, 130, "THE PATH IS LIT.");
}

static int keys_down(void) {
    return (~KEYINPUT) & 0x03FF;
}

static void place_actors(void) {
    restore_rect(old_px, old_py, 16, 16);
    restore_rect(old_wx, old_wy, 16, 16);
    restore_rect(48, 64, 16, 16);
    if (old_talk) restore_rect(8, 118, 224, 36);
    blit(px, py, TILE_PLAYER, 16);
    blit(48, 64, TILE_NPC, 16);
    blit(wx, wy, TILE_WISP + ((wisp_t >> 3) & 1) * 8, 16);
    /* Five-pixel crosses in reserved colors. The lantern view reads these. */
    cross(px + 5, py + 5, obj_palette[1]);
    cross(53, 69, obj_palette[2]);
    cross(wx + 5, wy + 5, obj_palette[3]);
    if (talk && HOST_FLAGS[0] == 0) show_talk();
    publish_dialogue();
    old_px = px;
    old_py = py;
    old_wx = wx;
    old_wy = wy;
    old_talk = talk;
}

int main(void) {
    DISPCNT = 0x0403;
    for (int i = 0; i < 240 * 160; i++) shadow[i] = bg_pixels[i];
    restore_bg();
    BG_PAL[0] = 0x0C63;
    DISPCNT = 0x0403;

    px = 88;
    py = 96;
    old_px = px;
    old_py = py;
    old_wx = 168;
    old_wy = 104;
    old_talk = 0;
    wx = 168;
    wy = 104;
    facing = 1;
    talk = 0;
    wisp_t = 0;
    wisp_dir = 1;

    for (;;) {
        wait_vblank();
        int keys = keys_down();
        int a = keys & 1;
        int b = keys & 2;
        if (talk) {
            if (a || b) talk = 0;
        } else {
            int nx = px, ny = py;
            if (keys & 16) { nx++; facing = 1; }
            if (keys & 32) { nx--; facing = -1; }
            if (keys & 64) ny--;
            if (keys & 128) ny++;
            if (!blocked(nx + 4, ny + 12) && !blocked(nx + 11, ny + 12)) {
                px = nx;
                py = ny;
            }
            int dx = px - 48;
            int dy = py - 64;
            if (dx < 0) dx = -dx;
            if (dy < 0) dy = -dy;
            if (a && dx < 28 && dy < 28) talk = 1;
        }

        wisp_t++;
        if ((wisp_t & 1) == 0) {
            int nx = wx + wisp_dir;
            if (nx < 140 || nx > 200 || blocked(nx + 8, wy + 12)) wisp_dir = -wisp_dir;
            else wx = nx;
            if ((wisp_t & 31) == 0) wy += (wisp_t & 32) ? 1 : -1;
            if (wy < 88) wy = 88;
            if (wy > 120) wy = 120;
        }
        place_actors();
    }
    return 0;
}
