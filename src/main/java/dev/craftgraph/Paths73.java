package dev.craftgraph;

import static java.lang.Math.*;

import java.util.*;

/** Route only obstructed links. Orthogonal coordinates are in canvas units. */
final class Paths73 {
  record Box(int left, int top, int right, int bottom) {
    Box {
      if (left >= right || top >= bottom) throw new IllegalArgumentException("Размер узла");
    }

    Box grow(int margin) {
      return new Box(left - margin, top - margin, right + margin, bottom + margin);
    }

    boolean crosses(int x, int y, int u, int v) {
      if (x != u && y != v) throw new IllegalArgumentException("Ожидался ортогональный отрезок");
      return min(x, u) < right && max(x, u) > left && min(y, v) < bottom && max(y, v) > top;
    }
  }

  record Point(int x, int y) {}

  record Step(int state, long cost, long score) implements Comparable<Step> {
    public int compareTo(Step b) {
      int c = Long.compare(score, b.score);
      if (c == 0) c = Long.compare(b.cost, cost);
      return c != 0 ? c : Integer.compare(state, b.state);
    }
  }

  final Map<Long, List<Box>> bins = new HashMap<>();
  int size;

  static long key(int x, int y) {
    return (long) x << 32 | (y & 0xffffffffL);
  }

  void add(Box rect) {
    size++;
    for (int x = rect.left >> 7; x <= rect.right >> 7; x++)
      for (int y = rect.top >> 7; y <= rect.bottom >> 7; y++)
        bins.computeIfAbsent(key(x, y), k -> new ArrayList<>()).add(rect);
  }

  Box first(int x, int y, int u, int v) {
    if (x != u && y != v) throw new IllegalArgumentException("Диагональ");
    int dx = Integer.compare(u, x), dy = Integer.compare(v, y);
    for (int bx = x >> 7, by = y >> 7; ; bx += dx, by += dy) {
      var cell = bins.get(key(bx, by));
      if (cell != null) for (var b : cell) if (b.crosses(x, y, u, v)) return b;
      if (bx == (u >> 7) && by == (v >> 7)) return null;
    }
  }

  boolean clear(int... path) {
    if (path.length < 4 || path.length % 2 != 0) return false;
    for (int i = 2; i < path.length; i += 2)
      if (first(path[i - 2], path[i - 1], path[i], path[i + 1]) != null) return false;
    return true;
  }

  // The first and last points are ports outside the two cards' padded bounds.
  // Only introduce coordinates for an obstacle when a proposed segment hits it.
  // This keeps long straight connections independent of the total graph size.
  int[] route(int... original) {
    if (original.length < 4 || original.length % 2 != 0) throw new IllegalArgumentException();
    if (clear(original)) return original;
    int sx = original[0],
        sy = original[1],
        tx = original[original.length - 2],
        ty = original[original.length - 1];
    if (first(sx, sy, sx, sy) != null || first(tx, ty, tx, ty) != null) return null;
    var xs = new TreeSet<Integer>(List.of(sx, tx));
    var ys = new TreeSet<Integer>(List.of(sy, ty));
    for (int i = 2; i < original.length - 2; i += 2) {
      xs.add(original[i]);
      ys.add(original[i + 1]);
    }
    for (int attempt = 0; attempt < 14; attempt++) {
      if (xs.size() * ys.size() > 4096) return null;
      Set<Box> hits = new LinkedHashSet<>();
      int[] answer =
          search(
              xs.stream().mapToInt(Integer::intValue).toArray(),
              ys.stream().mapToInt(Integer::intValue).toArray(),
              sx,
              sy,
              tx,
              ty,
              hits);
      if (answer != null) return answer;
      int count = xs.size() + ys.size();
      for (var b : hits) {
        xs.add(b.left);
        xs.add(b.right);
        ys.add(b.top);
        ys.add(b.bottom);
      }
      if (count == xs.size() + ys.size()) return null;
    }
    return null;
  }

  static long dist(int x, int y, int t, int v) {
    return abs((long) t - x) + abs((long) v - y);
  }

  int[] search(int[] xs, int[] ys, int sx, int sy, int tx, int ty, Set<Box> hits) {
    int w = xs.length, h = ys.length, total = w * h * 2;
    int origin = 2 * (Arrays.binarySearch(xs, sx) + w * Arrays.binarySearch(ys, sy));
    var cost = new long[total];
    Arrays.fill(cost, Long.MAX_VALUE);
    var prev = new int[total];
    Arrays.fill(prev, -1);
    PriorityQueue<Step> q = new PriorityQueue<>();
    for (int side = 0; side <= 1; side++) {
      cost[origin + side] = 0;
      q.add(new Step(origin + side, 0, dist(sx, sy, tx, ty)));
    }
    while (!q.isEmpty()) {
      Step s = q.poll();
      int id = s.state;
      if (s.cost != cost[id]) continue;
      int x = id / 2 % w, y = id / 2 / w;
      if (xs[x] == tx && ys[y] == ty) {
        ArrayDeque<Point> line = new ArrayDeque<>();
        int last = -1;
        for (int k = id; k != -1; k = prev[k]) {
          if ((k & 1) != last || prev[k] == -1)
            line.addFirst(new Point(xs[k / 2 % w], ys[k / 2 / w]));
          last = k & 1;
        }
        if (line.size() == 1) line.addLast(line.getFirst());
        int[] path = new int[line.size() * 2];
        int j = 0;
        for (var p : line) {
          path[j++] = p.x;
          path[j++] = p.y;
        }
        return path;
      }
      for (int dir = 0; dir < 4; dir++) {
        int u = x + (dir == 0 ? 1 : dir == 2 ? -1 : 0), v = y + (dir == 1 ? 1 : dir == 3 ? -1 : 0);
        if (u < 0 || v < 0 || u >= w || v >= h) continue;
        int k = 2 * (u + w * v) + (dir & 1);
        long next = s.cost + dist(xs[x], ys[y], xs[u], ys[v]) + ((dir & 1) == (id & 1) ? 0 : 16);
        if (next >= cost[k]) continue;
        Box b = first(xs[x], ys[y], xs[u], ys[v]);
        if (b != null) {
          hits.add(b);
          continue;
        }
        prev[k] = id;
        cost[k] = next;
        q.add(new Step(k, next, next + dist(xs[u], ys[v], tx, ty)));
      }
    }
    return null;
  }
}
