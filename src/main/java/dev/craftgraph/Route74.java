package dev.craftgraph;

import static java.lang.Math.*;

import java.util.Arrays;

/** The directed polyline used for both rasterization and distance sampling. */
final class Route74 {
  final int style, steps;
  int[] x = new int[12], y = new int[12];
  double[] lengths = new double[12];
  int size;

  Route74(int style, int steps, boolean mini, int kind, int... pts) {
    this.style = style;
    this.steps = steps;
    add(pts[0], pts[1]);
    if (kind == 0) draw(mini, pts);
    else simple(mini, pts[0], pts[1], pts[2], pts[3], kind == 2);
  }

  void add(int u, int v) {
    if (size > 0 && x[size - 1] == u && y[size - 1] == v) return;
    if (size == x.length) {
      x = Arrays.copyOf(x, size * 2);
      y = Arrays.copyOf(y, size * 2);
      lengths = Arrays.copyOf(lengths, size * 2);
    }
    x[size] = u;
    y[size] = v;
    if (size != 0) lengths[size] = lengths[size - 1] + Math.hypot(u - x[size - 1], v - y[size - 1]);
    size++;
  }

  double length() {
    return lengths[size - 1];
  }

  int at(double d, int[] out) {
    int i = Arrays.binarySearch(lengths, 0, size, d);
    if (i >= 0) return out[i];
    i = -1 - i;
    if (i == 0) return out[0];
    if (i >= size) return out[size - 1];
    return out[i - 1]
        + (int)
            Math.round(
                (d - lengths[i - 1]) * (out[i] - out[i - 1]) / (lengths[i] - lengths[i - 1]));
  }

  void draw(boolean mini, int... pts) {
    int n = pts.length, x = pts[0], y = pts[1];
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
          add(sx, sy);
          x = sx;
          y = sy;
          int count = min(steps, r);
          for (int j = 1; j <= count; j++) {
            double t = j / (double) count, s = 1 - t;
            int u = (int) round(s * s * sx + 2 * s * t * a + t * t * ex),
                v = (int) round(s * s * sy + 2 * s * t * b + t * t * ey);
            add(u, v);
            x = u;
            y = v;
          }
          continue;
        }
      }
      add(a, b);
      x = a;
      y = b;
    }
  }

  void simple(boolean mini, int x, int y, int u, int v, boolean vertical) {
    int m = (x + u) / 2, h = (y + v) / 2;
    if (style == 2) {
      int count = steps * 2, xx = x, yy = y;
      for (int i = 1; i <= count; i++) {
        double t = (double) i / count, s = 1 - t;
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
        add(a, b);
        xx = a;
        yy = b;
      }
    } else if (vertical) draw(mini, x, y, x, h, u, h, u, v);
    else draw(mini, x, y, m, y, m, v, u, v);
  }
}
