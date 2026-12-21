package dev.craftgraph;

import static java.lang.Math.*;

import java.util.*;

final class Layout72 {
  record Point(int x, int y) {}

  // The border and the slot count must stay inside the card even at 10% zoom.
  static float iconScale(int w, int h, double zoom) {
    return (float) min(min((w - 2) / 34., (h - 2) / 24.), min(3.35, .86 / zoom));
  }

  static Point origin(int x, int y, int w, int h, int dir) {
    return new Point(
        x + (dir == 0 ? -3 : dir == 1 ? w + 3 : w / 2),
        y + (dir == 2 ? -3 : dir == 3 ? h + 3 : h / 2));
  }

  static int mix(int a, int aw, int b, int bw, float f) {
    return round(b + (a - b + (aw - bw) * .5f) * (1 - f));
  }

  record Box(int x, int y, int w, int h) {
    boolean hits(Box b, int u, int v) {
      return x + u < b.x + b.w + 4
          && x + w + u + 4 > b.x
          && y + v < b.y + b.h + 4
          && y + h + v + 4 > b.y;
    }
  }

  static int snap(int n, int grid) {
    return (int) round(n / (double) grid) * grid;
  }

  static Point oriented(int x, int y, int w, int h, int dir) {
    return switch (dir) {
      case 1 -> new Point(-x - w, y);
      case 2 -> new Point(y, x);
      case 3 -> new Point(y, -x - h);
      default -> new Point(x, y);
    };
  }

  static final class Index {
    final Map<Long, List<Box>> buckets = new HashMap<>();

    static long key(int x, int y) {
      return ((long) x << 32) ^ (y & 0xffffffffL);
    }

    void add(Box b) {
      for (int x = b.x >> 7; x <= (b.x + b.w) >> 7; x++)
        for (int y = b.y >> 7; y <= (b.y + b.h) >> 7; y++)
          buckets.computeIfAbsent(key(x, y), k -> new ArrayList<>()).add(b);
    }

    boolean free(List<Box> boxes, int u, int v) {
      for (Box b : boxes)
        for (int x = (b.x + u - 4) >> 7; x <= (b.x + u + b.w + 4) >> 7; x++)
          for (int y = (b.y + v - 4) >> 7; y <= (b.y + v + b.h + 4) >> 7; y++) {
            var list = buckets.get(key(x, y));
            if (list != null) for (Box a : list) if (b.hits(a, u, v)) return false;
          }
      return true;
    }

    // Search complete rings to get the closest legal translation for the entire group.
    Point nearest(List<Box> boxes, int dx, int dy, int grid) {
      if (free(boxes, dx, dy)) return new Point(dx, dy);
      long best = Long.MAX_VALUE;
      Point answer = null;
      for (int n = 1; n <= 512 && (long) n * n < best; n++)
        for (int i = -n; i <= n; i++) {
          long d = (long) i * i + (long) n * n;
          if (d >= best) continue;
          for (int s = 0; s < 4; s++) {
            int x = dx + (s < 2 ? i : s == 2 ? n : -n) * grid,
                y = dy + (s >= 2 ? i : s == 0 ? n : -n) * grid;
            if (free(boxes, x, y)) {
              best = d;
              answer = new Point(x, y);
              break;
            }
          }
        }
      if (answer != null) return answer;
      int edge =
          buckets.values().stream()
              .flatMap(Collection::stream)
              .mapToInt(b -> b.x + b.w + 4)
              .max()
              .orElse(0);
      int start = boxes.stream().mapToInt(Box::x).min().orElse(0);
      return new Point(dx + max(0, (int) ceil((edge - start - dx) / (double) grid)) * grid, dy);
    }
  }

  static Map<String, List<String>> edges(Collection<Planner.Link> links, boolean upstream) {
    Map<String, List<String>> map = new HashMap<>();
    for (var l : links)
      map.computeIfAbsent(upstream ? l.target() : l.source(), k -> new ArrayList<>())
          .add(upstream ? l.source() : l.target());
    return map;
  }

  static void reach(Set<String> seen, Map<String, List<String>> graph) {
    var queue = new ArrayDeque<>(seen);
    while (!queue.isEmpty())
      for (String id : graph.getOrDefault(queue.removeFirst(), List.of()))
        if (seen.add(id)) queue.addLast(id);
  }

  static void depths(
      Map<String, Integer> depth,
      Map<String, List<String>> graph,
      Set<String> open,
      Set<String> loop) {
    var seeds = Set.copyOf(depth.keySet());
    var queue = new ArrayDeque<>(depth.keySet());
    var pending = new HashSet<>(seeds);
    while (!queue.isEmpty()) {
      String id = queue.removeFirst();
      pending.remove(id);
      if (!open.contains(id)) continue;
      int level = depth.get(id) + 1;
      for (String src : graph.getOrDefault(id, List.of())) {
        if (seeds.contains(src) || level > graph.size() + 1) continue;
        if (depth.containsKey(src)
            && (depth.get(src) >= level || loop.contains(src) && loop.contains(id))) continue;
        depth.put(src, level);
        if (pending.add(src)) queue.addLast(src);
      }
    }
  }
}
