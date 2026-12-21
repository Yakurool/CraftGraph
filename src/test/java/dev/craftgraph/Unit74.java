package dev.craftgraph;

import java.util.*;

public class Unit74 {
  static void check(boolean ok, String name) {
    if (!ok) throw new AssertionError(name);
    System.out.println("PASS " + name);
  }

  public static void main(String[] args) {
    for (int curve = 0; curve < 3; curve++)
      for (int dir = 0; dir < 4; dir++) {
        int x = dir < 2 ? (dir == 0 ? 120 : -120) : 68, y = dir < 2 ? 68 : (dir == 2 ? 120 : -120);
        var p = new Route74(curve, 12, false, dir < 2 ? 1 : 2, 0, 0, x, y);
        boolean ok =
            p.at(0, p.x) == 0
                && p.at(0, p.y) == 0
                && p.at(p.length(), p.x) == x
                && p.at(p.length(), p.y) == y;
        for (double d = 0; d < p.length(); d += 1) {
          int dx = p.at(d + 1, p.x) - p.at(d, p.x), dy = p.at(d + 1, p.y) - p.at(d, p.y);
          ok &= dx * x >= 0 && dy * y >= 0 && Math.hypot(dx, dy) <= 1.5;
        }
        check(ok, "directed motion, curve " + curve + ", orientation " + dir);
      }
    var a = new Route74(0, 10, false, 0, 50, 5, 50, 5, 10, 5, 10, -55, 60, -55);
    check(
        a.size == 4
            && a.length() == 150
            && a.at(45, a.x) == 10
            && a.at(45, a.y) == 0
            && a.at(110, a.x) == 20,
        "detour and duplicate vertices");
    var b = new Route74(1, 10, true, 0, 50, 5, 10, 5, 10, -55, 60, -55);
    check(b.length() < 150 && b.size > 4 && b.at(b.length(), b.x) == 60, "rounded HUD detour");
    var layers = new TreeMap<Integer, List<String>>();
    layers.put(0, new ArrayList<>(List.of("x", "y")));
    layers.put(1, new ArrayList<>(List.of("b", "a")));
    Arrange74.order(
        layers,
        Map.of("x", List.of("a"), "y", List.of("b")),
        Map.of("a", List.of("x"), "b", List.of("y")));
    check(layers.get(1).equals(List.of("a", "b")), "uncross two independent branches");
  }
}
