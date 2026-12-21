package dev.craftgraph;

import static dev.craftgraph.Paths73.*;

import java.util.*;

public final class PathsTest73 {
  static int n;

  static void check(boolean yes, String message) {
    if (!yes) throw new AssertionError(message);
    System.out.println("PASS " + (++n) + " " + message);
  }

  static boolean safe(int[] path, List<Box> bounds, int x, int y, int u, int v) {
    if (path == null
        || path.length < 4
        || path[0] != x
        || path[1] != y
        || path[path.length - 2] != u
        || path[path.length - 1] != v) return false;
    for (int j = 2; j < path.length; j += 2) {
      int a = path[j - 2], b = path[j - 1], c = path[j], d = path[j + 1];
      if (a != c && b != d) return false;
      for (var rect : bounds) if (rect.crosses(a, b, c, d)) return false;
    }
    return true;
  }

  public static void main(String[] args) {
    var index = new Paths73();
    int[] direct = {-240, 32, 120, 32};
    check(index.route(direct) == direct, "unchanged unobstructed wire");
    var card = new Box(-170, -18, -20, 85).grow(6);
    index.add(card);
    var obstacles = List.of(card);
    check(safe(index.route(direct), obstacles, -240, 32, 120, 32), "left to right");
    check(safe(index.route(120, 32, -240, 32), obstacles, 120, 32, -240, 32), "right to left");
    check(safe(index.route(-102, -115, -102, 112), obstacles, -102, -115, -102, 112), "down");
    check(safe(index.route(-102, 112, -102, -115), obstacles, -102, 112, -102, -115), "up");
    check(index.route(-100, 0, 120, 0) == null, "no route from inside an obstacle");
    Random rand = new Random(73);
    for (int t = 0; t < 500; t++) {
      int x = -550, y = rand.nextInt(-200, 200), u = 580, v = rand.nextInt(-200, 200);
      var field = new Paths73();
      List<Box> boxes = new ArrayList<>();
      for (int i = 0; i < 12; i++) {
        int l = rand.nextInt(-410, 360), a = rand.nextInt(-200, 200);
        var r = new Box(l, a, l + rand.nextInt(50, 150), a + rand.nextInt(40, 120)).grow(6);
        field.add(r);
        boxes.add(r);
      }
      int[] path = field.route(x, y, 0, y, 0, v, u, v);
      if (!safe(path, boxes, x, y, u, v))
        throw new AssertionError("case " + t + " " + Arrays.toString(path));
    }
    check(true, "500 deterministic obstacle fields");
    var many = new Paths73();
    for (int i = 0; i < 3000; i++)
      many.add(
          new Box(i % 100 * 192, i / 100 * 132, i % 100 * 192 + 145, i / 100 * 132 + 103).grow(5));
    for (int i = 0; i < 30; i++) {
      int y = i * 132 + 36;
      int[] route = many.route(-50, y, 19200, y);
      if (route == null || !many.clear(route)) throw new AssertionError("lane " + i);
    }
    check(true, "30 long routes on a 3000-card canvas");
  }
}
