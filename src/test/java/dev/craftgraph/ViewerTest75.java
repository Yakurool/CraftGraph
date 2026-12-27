package dev.craftgraph;

public class ViewerTest75 {
  static class Screen {}
  static class Wrapper extends Screen {}
  static class Extended extends Wrapper {}

  private static void check(boolean ok, String label) {
    if (!ok) throw new AssertionError(label);
    System.out.println("PASS " + label);
  }

  public static void main(String[] args) {
    String name = Screen.class.getName();
    check(Viewer75.isType(Screen.class, name), "viewer screen");
    check(Viewer75.isType(Extended.class, name), "inherited viewer screen");
    check(!Viewer75.isType(String.class, name), "unrelated screen");
    check(Viewer75.inside(-12, 12, 320) == 0, "button at left edge");
    check(Viewer75.inside(314, 12, 320) == 308, "button at right edge");
    check(Viewer75.inside(32, 12, 320) == 32, "unchanged recipe anchor");
  }
}
