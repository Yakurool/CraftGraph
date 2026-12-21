package dev.craftgraph;

import net.minecraft.client.gui.GuiGraphics;

final class Pixels71 {
  // Icons 14..32. Each row is a 13-bit scan line.
  private static final int[][] EXTRA = {
    {0, 0x1ffc, 0x1004, 0x1004, 0x1ffc, 0x1004, 0x1004, 0x1ffc, 0x1004, 0x1004, 0x1ffc, 0, 0},
    {0x1fc, 0x104, 0x104, 0x1fc, 0x40, 0x7fc, 0x404, 0x404, 0x1f1f, 0x1111, 0x1111, 0x1f1f, 0},
    {0, 0x3f8, 0x208, 0x248, 0x248, 0x7fe, 0x7fe, 0x7fe, 0x248, 0x248, 0x208, 0x3f8, 0},
    {0x40, 0x40, 0xe0, 0xe0, 0x1fff, 0xffe, 0x7fc, 0x3f8, 0x3f8, 0x77c, 0x71c, 0x608, 0},
    {0x1f0, 0x318, 0x60c, 0x60c, 0x60c, 0xffe, 0xffe, 0xf1e, 0xf1e, 0xfbe, 0xfbe, 0xffe, 0x7fc},
    {0, 0x1ff0, 0x1010, 0x1010, 0x17d0, 0x1016, 0x101c, 0x17b8, 0x1070, 0x10e0, 0x11c0, 0x1f80, 0},
    {0, 0x6, 0xf, 0x1e, 0x3c, 0x878, 0xcf0, 0x7e0, 0x3c0, 0x180, 0, 0, 0},
    {0x1fc, 0x104, 0x1fc, 0x40, 0x40, 0x7fc, 0x404, 0xe0e, 0xa0a, 0xe0e, 0, 0, 0},
    {
      0x1fff, 0x1001, 0x1001, 0x1ffd, 0x1001, 0x17f1, 0x1001, 0x13c1, 0x1001, 0x1181, 0x1001,
      0x1fff, 0
    },
    {0, 0x108, 0x39c, 0x7fe, 0xfff, 0x1fff, 0xffe, 0x7fc, 0x3f8, 0x1f0, 0xe0, 0x40, 0},
    {0, 0xe0, 0x3f8, 0xffe, 0x1f1f, 0x1e0f, 0x1e4f, 0x1e0f, 0x1f1f, 0xffe, 0x3f8, 0xe0, 0},
    {0, 0, 0x3ff, 0x7fe, 0xffc, 0x1ff8, 0xffc, 0x7fe, 0x3ff, 0, 0, 0, 0},
    {0xe0, 0xa0, 0xe0, 0x40, 0x7fc, 0x404, 0xe0e, 0xa0a, 0xe0e, 0x404, 0x1f1f, 0x1515, 0x1515},
    {0, 0, 0x7fc, 0x404, 0x404, 0x404, 0x5f4, 0x404, 0x404, 0x404, 0x7fc, 0, 0},
    {0x7fc, 0x7fc, 0, 0x404, 0x60c, 0x318, 0x1b0, 0xe0, 0x40, 0xe0, 0xa0, 0xe0, 0},
    {
      0x1000, 0x1f80, 0x1080, 0x1f80, 0x1000, 0x13fe, 0x1202, 0x13fe, 0x1000, 0x1f80, 0x1080,
      0x1f80, 0x1000
    },
    {0, 0x1fff, 0x1001, 0x1071, 0x1071, 0x1001, 0x1001, 0x1001, 0x1fff, 0x40, 0x40, 0x3f8, 0},
    {0, 0x100, 0x300, 0x600, 0xffc, 0x1ffe, 0xc03, 0x603, 0x303, 0x106, 0x1c, 0, 0},
    {0, 0x40, 0x20, 0x10, 0x1ff8, 0xc, 0x7fe, 0xc, 0x1ff8, 0x10, 0x20, 0x40, 0}
  };

  static int action(String s) {
    if (s.startsWith("Снять отмет")) return 4;
    if (s.startsWith("Снять")) return 0;
    if (s.startsWith("Вернул")) return 16;
    if (s.startsWith("Выделить")) return 3;
    if (s.startsWith("Выровнять")) return 29;
    if (s.startsWith("Раскрыть всё")) return 26;
    if (s.startsWith("Свернуть всё")) return 28;
    if (s.startsWith("Свернуть")) return 27;
    if (s.startsWith("Раскрыть")) return 2;
    if (s.startsWith("Изменить")) return 19;
    if (s.startsWith("Указать")) return 14;
    if (s.startsWith("Показать")) return 15;
    return 20;
  }

  static void icon(GuiGraphics g, int i, int x, int y, int base) {
    int[] scan = i >= 14 ? EXTRA[i - 14] : B2.MASK[i];
    int color =
        switch (i) {
          case 4, 17, 18 -> base == TreeScreen.MUTED ? base : TreeScreen.GOLD;
          case 13, 7 -> 0xffb3c6d9;
          case 19 -> 0xffffbc54;
          case 20 -> 0xff65e79b;
          case 9, 10, 15, 21 -> TreeScreen.TEAL;
          default -> base;
        };
    int highlight = Palette71.mix(color, 0xffffff, 40), shadow = Palette71.mix(color, 0x081020, 42);
    for (int j = 0; j < 13; j++) {
      int row = scan[j], above = j == 0 ? 0 : scan[j - 1], below = j == 12 ? 0 : scan[j + 1];
      for (int k = 0; k < 13; k++) {
        int bit = 4096 >> k;
        if ((row & bit) == 0) continue;
        if ((below & bit) == 0) g.fill(x + k, y + j + 1, x + k + 1, y + j + 2, 0xb000040c);
        int pixel = (below & bit) == 0 && j >= 6 ? shadow : (above & bit) == 0 ? highlight : color;
        if (i == 9 && k >= 8 && j >= 8) pixel = 0xffb48451;
        if (i == 6 && j < 5 && k > 2 && k < 9) pixel = 0xff8ad9ef;
        g.fill(x + k, y + j, x + k + 1, y + j + 1, pixel);
      }
    }
  }

  static void corners(GuiGraphics g, int x, int y, int w, int h) {
    if (w < 21 || h < 17) return;
    int theme = Options.get("theme");
    if (NetworkFrame.special()) {
      NetworkFrame.trim(g, x, y, w, h);
      return;
    }
    if (theme == 1) return;
    int tone = theme == 2 || theme == 4 ? TreeScreen.GOLD : TreeScreen.TEAL;
    for (int i = 0; i < 4; i++) {
      int u = (i & 1) == 0 ? x + 3 : x + w - 5, v = i < 2 ? y + 2 : y + h - 4;
      if (theme == 2) {
        g.fill(u - 1, v - 1, u + 2, v + 2, 0xff513216);
        g.fill(u - 1, v - 1, u + 1, v + 1, tone);
      } else if (theme == 4) {
        g.fill(u - 1, v, u + 2, v + 1, tone);
        g.fill(u, v - 1, u + 1, v + 2, tone);
      } else if (theme == Palette71.GRAPHITE) {
        g.fill(u - 1, v, u + 3, v + 1, tone);
        g.fill(u, v - 1, u + 1, v + 2, tone);
      } else g.fill(u, v, u + 2, v + 1, 0x77ffffff);
    }
  }
}
