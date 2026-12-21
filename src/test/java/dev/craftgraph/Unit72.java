package dev.craftgraph;

import static dev.craftgraph.Layout72.*;

import java.util.*;

public class Unit72 {
  static int n;

  static void check(boolean ok, String name) {
    if (!ok) throw new AssertionError(name);
    System.out.println("PASS " + (++n) + " " + name);
  }

  public static void main(String[] args) {
    for (int pct = 10; pct <= 75; pct++) {
      for (int[] size : new int[][] {{132, 43}, {132, 55}, {145, 103}, {172, 104}}) {
        float z = iconScale(size[0], size[1], pct / 100.);
        if (z <= 0 || z * 34 > size[0] - 1 || z * 24 > size[1] - 1)
          throw new AssertionError("icon overflow " + pct);
      }
    }
    check(true, "compact icons contained at 10 to 75 percent, 264 sizes");
    check(snap(-15, 8) == -16 && snap(21, 8) == 24, "snap in both quadrants");
    check(oriented(-100, 8, 90, 44, 0).equals(new Point(-100, 8)), "east");
    check(oriented(-100, 8, 90, 44, 1).equals(new Point(10, 8)), "west");
    check(oriented(-100, 8, 90, 44, 2).equals(new Point(8, -100)), "south");
    check(oriented(-100, 8, 90, 44, 3).equals(new Point(8, 56)), "north");
    Index index = new Index();
    index.add(new Box(0, 0, 20, 20));
    var group = List.of(new Box(-80, 0, 20, 20), new Box(0, 0, 20, 20));
    Point d = index.nearest(group, 0, 0, 8);
    check(
        d.x() * d.x() + d.y() * d.y() == 24 * 24 && index.free(group, d.x(), d.y()),
        "rigid nearest placement");
    var rnd = new Random(72);
    for (int test = 0; test < 400; test++) {
      Index idx = new Index();
      List<Box> fixed = new ArrayList<>();
      for (int i = 0; i < 8; i++) {
        var b =
            new Box(
                rnd.nextInt(300) - 150,
                rnd.nextInt(300) - 150,
                10 + rnd.nextInt(60),
                20 + rnd.nextInt(20));
        fixed.add(b);
        idx.add(b);
      }
      int u = rnd.nextInt(100) - 50, v = rnd.nextInt(100) - 50;
      Point r = idx.nearest(group, u, v, 8);
      int distance = (r.x() - u) * (r.x() - u) + (r.y() - v) * (r.y() - v);
      for (Box a : group)
        for (Box b : fixed) if (a.hits(b, r.x(), r.y())) throw new AssertionError("overlap");
      for (int x = u - 192; x <= u + 192; x += 8)
        for (int y = v - 192; y <= v + 192; y += 8)
          if ((x - u) * (x - u) + (y - v) * (y - v) < distance && idx.free(group, x, y))
            throw new AssertionError("not nearest");
    }
    check(true, "400 deterministic groups, nearest empty grid spot");
    var links =
        List.of(
            new Planner.Link("A", "C", "a"),
            new Planner.Link("A", "B", "a"),
            new Planner.Link("B", "C", "b"),
            new Planner.Link("Y", "X", "y"),
            new Planner.Link("X", "Y", "x"));
    var depth = new LinkedHashMap<String, Integer>();
    depth.put("C", 0);
    depth.put("X", 0);
    var up = edges(links, true);
    depths(depth, up, Set.of("C", "B", "X", "Y"), Set.of("X", "Y"));
    check(depth.get("A") == 2 && depth.get("Y") == 1, "shared upstream depth beside a cycle");
    Set<String> seen = new HashSet<>(Set.of("A"));
    reach(seen, edges(links, false));
    check(seen.equals(Set.of("A", "B", "C")), "highlight downstream");
    depth.clear();
    depth.put("C", 0);
    depths(depth, up, Set.of(), Set.of());
    check(depth.size() == 1, "folded branch");
    for (int dir = 0; dir < 4; dir++) {
      var start = origin(0, 0, 145, 103, dir);
      for (int phase = 6; phase <= 100; phase++) {
        float f = phase * .01f;
        int x = dir == 0 ? -180 : dir == 1 ? 192 : 0, y = dir == 2 ? -148 : dir == 3 ? 151 : 0;
        int cx = mix(start.x(), 0, x, 132, f) + 66, cy = mix(start.y(), 0, y, 104, f) + 52;
        if (!(cx + 66 * f <= 0 || cy + 52 * f <= 0 || cx - 66 * f >= 145 || cy - 52 * f >= 103))
          throw new AssertionError("crossing " + dir + " " + phase);
        int a = mix(0, 0, -61, 43, f), b = mix(0, 0, 0, 43, f);
        if (b - a < 43 * f) throw new AssertionError("siblings");
      }
      check(true, "95 transition positions, direction " + dir);
    }
  }
}
