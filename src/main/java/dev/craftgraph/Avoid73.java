package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;
import static java.lang.Math.*;

import java.util.*;

final class Avoid73 {
  private Paths73 index;
  private final Map<Planner.Link, int[]> large = new HashMap<>(), small = new HashMap<>();
  private static final int[] DEFAULT = new int[0];

  void reset(TreeScreen t) {
    index = null;
    large.clear();
    small.clear();
  }

  int[] bypass(TreeScreen t, Planner.Link l, Card a, Card b, boolean compact) {
    if (index == null) {
      index = new Paths73();
      for (var c : t.cards.values())
        index.add(
            new Paths73.Box(
                    c.x(),
                    c.y() - (t.goalLabels.containsKey(c.id()) ? 27 : 0),
                    c.x() + c.w(),
                    c.y() + c.h())
                .grow(4));
    }
    var cache = compact ? small : large;
    int[] path = cache.get(l);
    if (path == null) {
      path = compute(t, a, b, compact);
      cache.put(l, path);
    }
    return path.length == 0 ? null : path;
  }

  private int[] compute(TreeScreen t, Card a, Card b, boolean compact) {
    int dir = t.edit.dir, sign = dir % 2 == 0 ? 1 : -1;
    boolean vertical = dir >= 2;
    int ax = a.x() + a.w() / 2,
        ay = a.y() + a.h() / 2,
        bx = b.x() + b.w() / 2,
        by = b.y() + b.h() / 2;
    int x = ax, y = ay, u = bx, v = by;
    if (vertical) {
      y = sign > 0 ? a.y() + a.h() : a.y();
      v = sign > 0 ? b.y() : b.y() + b.h();
    } else {
      x = sign > 0 ? a.x() + a.w() : a.x();
      u = sign > 0 ? b.x() : b.x() + b.w();
    }
    int sx = x + (vertical ? 0 : 4 * sign),
        sy = y + (vertical ? 4 * sign : 0),
        tx = u - (vertical ? 0 : 4 * sign),
        ty = v - (vertical ? 4 * sign : 0);
    if (vertical && t.goalLabels.containsKey(a.id()) && sign < 0) sy -= 27;
    if (vertical && t.goalLabels.containsKey(b.id()) && sign > 0) ty -= 27;
    int mx = (sx + tx) / 2, my = (sy + ty) / 2;
    int[] basic =
        vertical
            ? new int[] {sx, sy, sx, my, tx, my, tx, ty}
            : new int[] {sx, sy, mx, sy, mx, ty, tx, ty};
    boolean clean = index.clear(basic);
    if (clean && !compact && t.offsets.isEmpty() && t.edit.pins.isEmpty()) return DEFAULT;
    if (clean && compact && abs(vertical ? ty - sy : tx - sx) < Options.get("gap") + 32)
      return DEFAULT;
    var detour = clean ? basic : index.route(basic);
    if (detour == null) return DEFAULT;
    int[] path = new int[detour.length + 4];
    System.arraycopy(detour, 0, path, 2, detour.length);
    path[0] = compact ? ax : x;
    path[1] = compact ? ay : y;
    path[path.length - 2] = compact ? bx : u;
    path[path.length - 1] = compact ? by : v;
    return path;
  }
}
