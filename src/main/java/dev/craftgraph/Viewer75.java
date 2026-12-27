package dev.craftgraph;

final class Viewer75 {
  private Viewer75() {}

  // Avoid resolving classes from an optional integration when that mod is absent.
  static boolean isType(Class<?> type, String name) {
    for (; type != null; type = type.getSuperclass())
      if (type.getName().equals(name)) return true;
    return false;
  }

  static int inside(int coordinate, int size, int extent) {
    return Math.max(0, Math.min(coordinate, extent - size));
  }
}
