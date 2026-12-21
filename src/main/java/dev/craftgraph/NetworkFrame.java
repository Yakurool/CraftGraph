package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;

import net.minecraft.client.gui.GuiGraphics;

/** Frame shapes for the shared interface. Palette and spacing remain controlled by CraftGraph. */
final class NetworkFrame {
  static final int TRACE = 5, QUARTZ = Palette71.QUARTZ, FLUIX = 7;

  static int style() {
    return Options.get("theme");
  }

  static boolean special() {
    int n = style();
    return n == TRACE || n == QUARTZ || n == FLUIX;
  }

  static int radius(int r) {
    return switch (style()) {
      case TRACE -> 1;
      case QUARTZ -> Math.min(3, r);
      case FLUIX -> r;
      default -> r;
    };
  }

  static void trim(GuiGraphics g, int x, int y, int w, int h) {
    switch (style()) {
      case TRACE -> {
        if (w > 60) {
          g.fill(x + 1, y + 1, x + 3, y + h - 1, TEAL);
          g.fill(x + w - 14, y, x + w - 5, y + 1, TEAL);
          g.fill(x + w - 15, y, x + w - 12, y + 3, TEAL);
        }
      }
      case QUARTZ -> {
        g.fill(x + 3, y + 1, x + w - 3, y + 2, 0xb0ffffff);
        g.fill(x + 1, y + 3, x + 2, y + h - 3, 0x88ffffff);
        g.fill(x + w - 2, y + 3, x + w - 1, y + h - 3, 0x5030446d);
        g.fill(x + 3, y + h - 2, x + w - 3, y + h - 1, 0x5530446d);
      }
      case FLUIX -> {
        if (w < 55) return;
        int cx = x + w / 2;
        for (int i = -2; i <= 2; i++) {
          int r = 2 - Math.abs(i);
          g.fill(cx - r, y + i, cx + r + 1, y + i + 1, i < 0 ? GOLD : TEAL);
        }
        g.fill(cx - 15, y, cx - 4, y + 1, GOLD);
        g.fill(cx + 5, y, cx + 16, y + 1, GOLD);
      }
    }
  }

  static void card(GuiGraphics g, int x, int y, int w, int h, int edge, boolean header) {
    int r = style() == FLUIX ? 6 : radius(5);
    B2.shape(g, x + 2, y + 3, w, h, r, style() == QUARTZ ? 0x46233959 : 0x88000005);
    B2.plate(g, x, y, w, h, r, edge, PAPER);
    if (header) {
      g.fillGradient(
          x + 3, y + 3, x + w - 3, y + 16, B2.header, style() == TRACE ? B2.header : PAPER);
      g.fill(x + 2, y + 16, x + w - 2, y + 17, edge);
      g.fill(x + 3, y + h - 20, x + w - 3, y + h - 19, B2.LINE);
    }
    if (style() == TRACE) {
      g.fill(x + 1, y + 1, x + 3, y + h - 1, edge == EDGE ? TEAL : edge);
      for (int i = 0; i < 3; i++)
        g.fill(x + w - 32 + i * 5, y + h - 4, x + w - 29 + i * 5, y + h - 2, i == 0 ? GOLD : edge);
    } else if (style() == QUARTZ) {
      g.fill(x + 3, y + 3, x + 5, y + (header ? 15 : h - 3), edge == EDGE ? TEAL : edge);
      g.fill(x + 7, y + h - 2, x + w - 7, y + h - 1, EDGE);
    } else {
      for (int i = 0; i < 5; i++) {
        g.fill(x + 5 - i, y + 1 + i, x + 7 - i, y + 2 + i, GOLD);
        g.fill(x + w - 7 + i, y + h - 2 - i, x + w - 5 + i, y + h - 1 - i, GOLD);
      }
    }
  }

  static boolean grid(
      GuiGraphics g, int l, int t, int w, int h, double px, double py, int step, int tint) {
    if (!special()) return false;
    int size = style() == FLUIX ? step * 2 : step;
    int col = Palette71.mix(DARK, EDGE, Math.min(100, Options.get("mesh") * 2));
    int startX = l + Math.floorMod((int) px - l, size),
        startY = t + Math.floorMod((int) py - t, size);
    if (style() == FLUIX) {
      startX -= size;
      startY -= size;
    }
    if (style() == QUARTZ) {
      for (int x = l + Math.floorMod((int) px - l, size * 3); x < w; x += size * 3)
        g.fill(x, t, x + 1, h, tint);
      for (int y = t + Math.floorMod((int) py - t, size * 3); y < h; y += size * 3)
        g.fill(l, y, w, y + 1, tint);
    }
    for (int x = startX; x < w; x += size)
      for (int y = startY; y < h; y += size) {
        if (style() == TRACE) {
          g.fill(x, y, x + 1, y + 1, col);
          if (Math.floorMod((int) px - x, size * 4) == 0
              && Math.floorMod((int) py - y, size * 4) == 0) {
            g.fill(x - 2, y, x + 3, y + 1, col);
            g.fill(x, y - 2, x + 1, y + 3, col);
          }
        } else if (style() == QUARTZ) g.fill(x, y, x + 1, y + 1, col);
        else {
          for (int i = 0; i < size; i += 3) {
            g.fill(x + i, y + i, x + i + 2, y + i + 2, tint);
            g.fill(x + i, y + size - i, x + i + 2, y + size - i + 2, tint);
          }
          g.fill(x - 1, y - 1, x + 2, y + 2, col);
        }
      }
    return true;
  }
}
