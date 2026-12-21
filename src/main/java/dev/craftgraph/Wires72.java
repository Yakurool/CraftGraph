package dev.craftgraph;

import static java.lang.Math.*;

import com.mojang.math.Axis;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphics;

final class Wires72 {
  static void segment(GuiGraphics g, int x, int y, int u, int v, int col, boolean ready) {
    if (x == u && y == v) return;
    if (x == u || y == v) {
      Options.path(g, x, y, u, v, col, ready);
      return;
    }
    g.pose().pushPose();
    g.pose().translate(x, y, 0);
    g.pose().mulPose(Axis.ZP.rotation((float) atan2(v - y, u - x)));
    Options.path(g, 0, 0, (int) round(hypot(v - y, u - x)), 0, col, ready);
    g.pose().popPose();
  }

  private record Key(int style, int steps, int kind, boolean mini, int[] points) {
    @Override
    public int hashCode() {
      return Arrays.hashCode(points) * 31 + kind * 3 + style;
    }

    @Override
    public boolean equals(Object obj) {
      return obj instanceof Key k
          && k.kind == kind
          && k.style == style
          && k.steps == steps
          && k.mini == mini
          && Arrays.equals(k.points, points);
    }
  }

  private static final java.util.Map<Key, Route74> cache =
      new java.util.LinkedHashMap<>(128, .75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Key, Route74> e) {
          return size() > 2048;
        }
      };
  private static int budget;

  static void frame() {
    budget = Options.get("parcelLimit");
  }

  private final TreeScreen screen;
  private final String item;

  Wires72(TreeScreen screen, String item) {
    this.screen = screen;
    this.item = item;
  }

  void simple(
      GuiGraphics g,
      int col,
      boolean ready,
      float f,
      boolean mini,
      int x,
      int y,
      int u,
      int v,
      boolean vertical) {
    route(g, col, ready, f, mini, vertical ? 2 : 1, new int[] {x, y, u, v});
  }

  void draw(GuiGraphics g, int col, boolean ready, float f, boolean mini, int... pts) {
    route(g, col, ready, f, mini, 0, pts);
  }

  private void route(
      GuiGraphics g, int col, boolean ready, float f, boolean mini, int kind, int[] pts) {
    var key = new Key(Options.get("curve"), Options.get("detailSteps"), kind, mini, pts);
    var path = cache.get(key);
    if (path == null) {
      path = new Route74(key.style, key.steps, mini, kind, pts.clone());
      if (f >= 1 && screen.moving == null) cache.put(key, path);
    }
    double stop = path.length() * f;
    for (int i = 1; i < path.size; i++) {
      if (path.lengths[i - 1] >= stop) break;
      int x = path.x[i - 1], y = path.y[i - 1];
      if (path.lengths[i] > stop) {
        segment(g, x, y, path.at(stop, path.x), path.at(stop, path.y), col, ready);
        break;
      }
      segment(g, x, y, path.x[i], path.y[i], col, ready);
    }
    int mode = Options.get("travel");
    if (mode == 0 || screen.canvasExport || budget <= 0 || stop < 3) return;
    boolean fluid = screen.c.fluids.containsKey(screen.c.representative(item));
    animate(
        g,
        path,
        stop,
        mini,
        fluid ? 4 + Options.get("liquidStyle") : mode,
        screen.icons.color(item),
        false);
  }

  void preview(GuiGraphics g, int x, int y, int w, int mode) {
    var path = new Route74(1, 8, true, 1, x, y - 3, x + w, y + 3);
    for (int i = 1; i < path.size; i++)
      segment(g, path.x[i - 1], path.y[i - 1], path.x[i], path.y[i], TreeScreen.EDGE, false);
    if (mode != 0)
      animate(g, path, path.length(), false, mode, mode >= 4 ? 0xff409ff0 : TreeScreen.TEAL, true);
  }

  private void animate(
      GuiGraphics g, Route74 path, double stop, boolean mini, int mode, int tint, boolean preview) {
    double scale = mini ? .48 : 1;
    double spacing = max(4, (mode == 4 ? 16 : 56) * scale * 100 / Options.get("density"));
    double speed = Options.get(mode >= 4 ? "liquidSpeed" : "velocity") * scale;
    double phase;
    double length = path.length();
    int count = max(1, (int) round(length / spacing));
    spacing = length / count;
    phase = (Options.clock() * .001 * speed) % spacing;
    int size = max(2, (int) round(Options.get("parcel") * scale));
    int col = 0xff000000 | (tint & 0xffffff);
    for (double d = phase; d <= stop && (preview || budget > 0); d += spacing) {
      int x = path.at(d, path.x), y = path.at(d, path.y);
      if (!preview
          && !mini
          && (x * screen.zoom + screen.dx < TreeScreen.LEFT - size
              || x * screen.zoom + screen.dx > screen.area + size
              || y * screen.zoom + screen.dy < TreeScreen.TOP - size
              || y * screen.zoom + screen.dy > screen.height + size)) continue;
      if (!preview) budget--;
      int radius = mode == 5 ? max(2, size / 4) : max(1, size / 6);
      if (mode == 3 || mode == 4) {
        int n = (int) (mode == 4 ? spacing : Options.get("trail") * scale);
        for (int j = 1; j <= n; j++) {
          double tail = d - j;
          if (tail < 0) break;
          int a = path.at(tail, path.x), b = path.at(tail, path.y);
          g.fill(
              a - 1,
              b - 1,
              a + 2,
              b + 2,
              ((int) (210 * (1. - j / (n + 1.))) << 24) | (col & 0xffffff));
        }
      }
      if (mode != 1) {
        int alpha = Options.get("aura") * 150 / 100;
        g.fill(
            x - radius - 2,
            y - radius - 2,
            x + radius + 2,
            y + radius + 2,
            (alpha << 24) | (col & 0xffffff));
        g.fill(x - radius, y - radius, x + radius + 1, y + radius + 1, col);
        if (mode == 5) g.fill(x, y - radius - 2, x + 1, y + 1, col);
        g.fill(x - 1, y - 1, x + 1, y + 1, 0xc0ffffff);
      }
      if (mode == 1 || mode == 3) {
        g.pose().pushPose();
        try {
          g.pose().translate(x - size * .5, y - size * .5, 0);
          g.pose().scale(size / 16f, size / 16f, 1);
          screen.icons.draw(g, item, 0, 0);
        } finally {
          g.pose().popPose();
        }
      }
    }
  }
}
