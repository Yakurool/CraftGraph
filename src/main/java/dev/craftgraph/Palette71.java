package dev.craftgraph;

import java.util.*;

record Palette71(
    String title,
    int back,
    int card,
    int edge,
    int text,
    int muted,
    int accent,
    int header,
    int active,
    int gold) {
  static final List<Palette71> ALL =
      List.of(
          new Palette71(
              "Continuum",
              0x080f20,
              0x19233b,
              0x7c98bd,
              0xecf1f7,
              0xb4c6df,
              0x64eafb,
              0x273b57,
              0x075976,
              0xffcb70),
          new Palette71(
              "Vanilla", 0x959595, 0xc6c6c6, 0x333333, 0x191919, 0x393939, 0x124b18, 0xdddddd,
              0x96c778, 0x653800),
          new Palette71(
              "Industrial",
              0x1b1410,
              0x37271b,
              0xbd884c,
              0xffeed3,
              0xe5c397,
              0xffb940,
              0x4f3420,
              0x754116,
              0xffdf71),
          new Palette71(
              "МЭ • Кварц",
              0xbdcbd9,
              0xeff4fc,
              0x637b99,
              0x152947,
              0x344c6c,
              0x164aac,
              0xd7e3f7,
              0xb7d2fa,
              0x854012),
          new Palette71(
              "Arcane", 0x100b1f, 0x281638, 0xca9b59, 0xfff1ff, 0xd4b9e6, 0xe6a8ff, 0x3c214e,
              0x65347a, 0xffd26c),
          new Palette71(
              "МЭ • Контур",
              0x08151b,
              0x102932,
              0x3f8392,
              0xd7faf7,
              0x93bdc4,
              0x4bf5cc,
              0x163a43,
              0x15564f,
              0xffc36e),
          new Palette71(
              "Графит", 0x090e13, 0x182127, 0x62818d, 0xe1f8ff, 0xaac0ca, 0x47d7ff, 0x22343e,
              0x104e67, 0x9be5ff),
          new Palette71(
              "МЭ • Флюикс",
              0x110e21,
              0x221b37,
              0x8061ab,
              0xf5ebff,
              0xc9bbdf,
              0xd4acff,
              0x392655,
              0x593387,
              0xffc461));

  static Palette71 of(int n) {
    return ALL.get(Math.clamp(n, 0, ALL.size() - 1));
  }

  static int opaque(int c) {
    return c | 0xff000000;
  }

  static int mix(int a, int b, int percent) {
    int t = Math.clamp(percent, 0, 100), c = 0xff000000;
    for (int shift = 0; shift < 24; shift += 8)
      c |= ((((a >>> shift) & 255) * (100 - t) + ((b >>> shift) & 255) * t) / 100) << shift;
    return c;
  }

  static final int QUARTZ = 3, GRAPHITE = 6;
  static final String VERSION = "paletteRev";

  /**
   * 0.7.1.1 used 3 for the old ME preset and 6 for the Quartz preview. Keep manually edited colours
   * with the frame they were designed for.
   */
  static void upgrade(Map<String, Integer> map) {
    if (map == null || map.getOrDefault(VERSION, 0) > 0) return;
    int previous = map.getOrDefault("theme", 0);
    if (previous != QUARTZ && previous != GRAPHITE) return;
    var oldColors = new HashMap<String, Integer>();
    apply(oldColors, previous == QUARTZ ? GRAPHITE : QUARTZ);
    oldColors.remove("theme");
    oldColors.remove(VERSION);
    boolean edited =
        oldColors.entrySet().stream()
            .anyMatch(
                e -> map.containsKey(e.getKey()) && !e.getValue().equals(map.get(e.getKey())));
    if (!edited) apply(map, QUARTZ);
    else {
      oldColors.forEach(map::putIfAbsent);
      map.put("theme", previous == QUARTZ ? GRAPHITE : QUARTZ);
      map.put(VERSION, 1);
    }
  }

  static void apply(Map<String, Integer> map, int n) {
    map.put(VERSION, 1);
    var p = of(n);
    map.put("theme", ALL.indexOf(p));
    map.put("back", p.back);
    map.put("card", p.card);
    map.put("edge", p.edge);
    map.put("text", p.text);
    map.put("accent", p.accent);
    map.put("muted", p.muted);
    map.put("header", p.header);
    map.put("active", p.active);
    map.put("gold", p.gold);
  }
}
