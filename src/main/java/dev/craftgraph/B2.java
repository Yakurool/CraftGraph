package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;

import net.minecraft.client.gui.GuiGraphics;

final class B2 {
  static int header, active;

  static void refresh() {
    PAPER = Options.rgb("card");
    EDGE = Options.rgb("edge");
    INK = Options.rgb("text");
    DARK = Options.rgb("back");
    TEAL = Options.rgb("accent");
    GOLD = Options.rgb("gold");
    MUTED = Options.rgb("muted");
    GREEN = Options.rgb("down");
    if (NetworkFrame.style() == NetworkFrame.QUARTZ && GREEN == 0xff62e995) GREEN = 0xff006545;
    RED = Options.rgb("up");
    SKY = TEAL;
    PERI = EDGE;
    LINE = Palette71.mix(PAPER, EDGE, 48);
    header = Options.rgb("header");
    active = Options.rgb("active");
  }

  static int SKY = 0xff1fe5f8, PERI = 0xffa995f7, LINE = 0xff435878;

  static void flow(GuiGraphics g, int x, int y, int len) {
    g.fill(x, y, x + len, y + 2, TEAL);
    if (Options.on("arrows") && Options.time() > 0) {
      int advance = (int) ((Options.time() % 1120) * len / 1120);
      g.fill(x + advance, y, x + Math.min(len, advance + 3), y + 2, INK);
    }
  }

  static void shape(GuiGraphics g, int x, int y, int w, int h, int r, int col) {
    if (w < 1 || h < 1) return;
    r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
    g.fill(x + r, y, x + w - r, y + h, col);
    for (int k = 0; k < r; k++) {
      g.fill(x + k, y + r - k, x + k + 1, y + h - r + k, col);
      g.fill(x + w - k - 1, y + r - k, x + w - k, y + h - r + k, col);
    }
  }

  static void plate(GuiGraphics g, int x, int y, int w, int h, int r, int edge, int fill) {
    r = NetworkFrame.radius(r);
    shape(g, x, y, w, h, r, edge);
    shape(g, x + 1, y + 1, w - 2, h - 2, r - 1, fill);
    g.fill(x + r + 1, y + 1, x + w - r - 1, y + 2, 0x33ffffff);
    g.fill(x + r, y + h - 2, x + w - r, y + h - 1, 0x55000000);
    Pixels71.corners(g, x, y, w, h);
  }

  static void title(GuiGraphics g, int x, int y, int w, int h, boolean active) {
    plate(g, x, y, w, h, 4, active ? SKY : EDGE, active ? B2.active : header);
    g.fillGradient(
        x + 2,
        y + 2,
        x + w - 2,
        y + h - 2,
        Palette71.mix(active ? B2.active : header, INK, 9),
        active ? B2.active : PAPER);
    if (active && !NetworkFrame.special()) {
      for (int j = 0; j < h - 4; j++) {
        int i = x + w - 18 - j;
        if (i < x + 9) break;
        g.fill(i, y + 2 + j, i + 8, y + 3 + j, (TEAL & 0xffffff) | 0x16000000);
        g.fill(i - 4, y + 2 + j, i - 2, y + 3 + j, (TEAL & 0xffffff) | 0x30000000);
      }
    }
    Pixels71.corners(g, x, y, w, h);
  }

  static void node(GuiGraphics g, int x, int y, int w, int h, int edge, boolean header) {
    if (NetworkFrame.special()) {
      NetworkFrame.card(g, x, y, w, h, edge, header);
      return;
    }
    shape(g, x + 3, y + 4, w, h, 5, 0xa0000309);
    plate(g, x, y, w, h, 5, edge, Options.rgb("card"));
    g.fillGradient(x + 2, y + 4, x + w - 2, y + h - 4, Palette71.mix(PAPER, B2.header, 40), PAPER);
    if (header) {
      g.fillGradient(
          x + 2,
          y + 3,
          x + w - 2,
          y + 16,
          edge == GREEN ? Palette71.mix(B2.header, GREEN, 25) : B2.header,
          PAPER);
      g.fill(x + 1, y + 16, x + w - 1, y + 17, edge);
      g.fill(x + 2, y + h - 20, x + w - 2, y + h - 19, LINE);
    }
    g.fill(x + 5, y + 1, x + w - 5, y + 2, 0x65ffffff);
    Pixels71.corners(g, x, y, w, h);
  }

  // 13x13 pixel icons, the same coordinate system as Minecraft's interface.
  static final int[][] MASK = {
    {
      0x1000, 0x1800, 0x1c00, 0x1e00, 0x1f00, 0x1f80, 0x1fc0, 0x1fe0, 0x1b00, 0x1180, 0x0180,
      0x00c0, 0x0040
    },
    {0x40, 0xe0, 0x1f0, 0x40, 0x444, 0xc46, 0x1fff, 0xc46, 0x444, 0x40, 0x1f0, 0xe0, 0x40},
    {0x1e0f, 0x1c07, 0x1c07, 0x1229, 0x110, 0, 0, 0, 0x110, 0x1229, 0x1c07, 0x1c07, 0x1e0f},
    {0x40, 0x1f0, 0x64c, 0x802, 0x802, 0x8e2, 0x1beb, 0x8e2, 0x802, 0x802, 0x64c, 0x1f0, 0x40},
    {0x1f0, 0x71c, 0x1c06, 0x1843, 0x1c41, 0x1e41, 0x61, 0x31, 0x19, 0x803, 0x606, 0x71c, 0x1f0},
    {
      0x1fff, 0x1001, 0x1019, 0x1019, 0x1001, 0x1101, 0x1381, 0x17c9, 0x1eed, 0x187f, 0x1039,
      0x1001, 0x1fff
    },
    {
      0x1ff0, 0x1ffc, 0x100e, 0x1006, 0x1006, 0x1006, 0x1ffe, 0x1ffe, 0x1806, 0x1806, 0x1806,
      0x1ffe, 0x1ffe
    },
    {0x1f0, 0x31c, 0x606, 0xc03, 0x1801, 0x1fff, 0x1001, 0x10e1, 0x10e1, 0x1001, 0x1001, 0x1fff, 0},
    {0x1c07, 0x0c06, 0x1c07, 0, 0, 0, 0, 0, 0, 0, 0x1c07, 0x0c06, 0x1c07},
    {0x7e0, 0xc30, 0x1818, 0x1008, 0x1008, 0x1008, 0x1818, 0xc30, 0x7f0, 0x18, 0xc, 6, 3},
    {0x78, 0xcc, 0x186, 0x306, 0x606, 0x1ffc, 0x1800, 0x1ffc, 0x606, 0x306, 0x186, 0xcc, 0x78},
    {
      0x1fff, 0x1001, 0x101d, 0x101d, 0x101d, 0x101d, 0x101d, 0x101d, 0x101d, 0x101d, 0x101d,
      0x1001, 0x1fff
    },
    {0, 0x1ff, 0x7ff, 0xc0, 0x1c0, 0x1fff, 0x1fff, 0x1c0, 0xc0, 0x7ff, 0x1ff, 0, 0},
    {0xe0, 0xee, 0xcee, 0x7fc, 0x71c, 0x1e0f, 0x1e0f, 0x1e0f, 0x71c, 0x7fc, 0xcee, 0xee, 0xe0}
  };

  static void icon(GuiGraphics g, int idx, int x, int y, int color) {
    Pixels71.icon(g, idx, x, y, color);
  }
}
