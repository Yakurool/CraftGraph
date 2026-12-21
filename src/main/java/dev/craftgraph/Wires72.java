package dev.craftgraph;

import static java.lang.Math.*;

import com.mojang.math.Axis;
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

  static void draw(GuiGraphics g, int col, boolean ready, float f, boolean mini, int... pts) {
    int style = Options.get("curve"), n = pts.length, x = pts[0], y = pts[1];
    if (f < 1) {
      double sum = 0;
      for (int i = 2; i < n; i += 2) sum += hypot(pts[i] - pts[i - 2], pts[i + 1] - pts[i - 1]);
      double len = f * sum;
      for (int i = 2; i < n; i += 2) {
        int a = pts[i - 2], b = pts[i - 1], du = pts[i] - a, dv = pts[i + 1] - b;
        double l = hypot(du, dv);
        if (l > len) {
          pts[i] = a + (int) round(du * len / l);
          pts[i + 1] = b + (int) round(dv * len / l);
          n = i + 2;
          break;
        }
        len -= l;
      }
    }
    int steps = Options.get("detailSteps");
    for (int i = 2; i < n; i += 2) {
      int a = pts[i], b = pts[i + 1];
      if (style > 0 && i < n - 2) {
        int du = pts[i + 2] - a, dv = pts[i + 3] - b;
        int r =
            min(
                min(abs(a - x) + abs(b - y), abs(du) + abs(dv)) / 2,
                style == 1 ? (mini ? 4 : 9) : 96);
        if (r >= 2) {
          int sx = a + Integer.signum(x - a) * r, sy = b + Integer.signum(y - b) * r;
          int ex = a + Integer.signum(du) * r, ey = b + Integer.signum(dv) * r;
          segment(g, x, y, sx, sy, col, ready);
          x = sx;
          y = sy;
          int count = min(steps, r);
          for (int j = 1; j <= count; j++) {
            double t = j / (double) count, s = 1 - t;
            int u = (int) round(s * s * sx + 2 * s * t * a + t * t * ex),
                v = (int) round(s * s * sy + 2 * s * t * b + t * t * ey);
            segment(g, x, y, u, v, col, ready);
            x = u;
            y = v;
          }
          continue;
        }
      }
      segment(g, x, y, a, b, col, ready);
      x = a;
      y = b;
    }
  }

  static void simple(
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
    int m = (x + u) / 2, h = (y + v) / 2;
    if (Options.get("curve") == 2) {
      int count = Options.get("detailSteps") * 2, xx = x, yy = y;
      for (int i = 1; i <= count; i++) {
        double t = f * i / count, s = 1 - t;
        int a =
            (int)
                round(
                    x * s * s * s
                        + 3 * (vertical ? x : m) * s * s * t
                        + 3 * (vertical ? u : m) * s * t * t
                        + u * t * t * t);
        int b =
            (int)
                round(
                    y * s * s * s
                        + 3 * (vertical ? h : y) * s * s * t
                        + 3 * (vertical ? h : v) * s * t * t
                        + v * t * t * t);
        segment(g, xx, yy, a, b, col, ready);
        xx = a;
        yy = b;
      }
    } else if (vertical) draw(g, col, ready, f, mini, x, y, x, h, u, h, u, v);
    else draw(g, col, ready, f, mini, x, y, m, y, m, v, u, v);
  }
}
