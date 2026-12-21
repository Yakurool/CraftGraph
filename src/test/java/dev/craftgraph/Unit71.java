package dev.craftgraph;

import static dev.craftgraph.Planner.*;

import java.util.*;

public final class Unit71 {
  static int n;

  static void test(boolean b, String name) {
    if (!b) throw new AssertionError(name);
    System.out.println("PASS " + (++n) + " " + name);
  }

  static Recipe r(String id, String station, boolean grid) {
    return new Recipe(id, id, station, grid, List.of(), List.of(new Output("key", 1, 1)));
  }

  public static void main(String[] args) {
    var credit = new Progress();
    credit.set("x", 8, 8, true);
    var full = Map.of("x", 8L);
    var half = Map.of("x", 4L);
    credit.observeLinked(full, Map.of(), true, 1);
    credit.observeLinked(Map.of(), full, true, 5);
    credit.observeLinked(half, full, true, 10);
    credit.observeLinked(half, half, true, 15);
    test(credit.combined(half, half).get("x") == 8, "partial return delayed storage");
    credit.observeLinked(half, Map.of(), true, 20);
    credit.observeLinked(full, Map.of(), true, 25);
    test(credit.combined(full, Map.of()).get("x") == 8, "full return delayed bag");
    credit.observeLinked(Map.of(), Map.of(), true, 30);
    credit.observeLinked(half, Map.of(), true, 90);
    test(credit.combined(half, Map.of()).get("x") == 12, "new production remains independent");
    var a = r("smelt", "furnace", false);
    var b = r("smelt2", "furnace", false);
    var c = r("blast", "blast", false);
    var d = r("secret", "hidden", false);
    var i =
        new StationIndex(
            List.of(d, a, b, c, a, r("plank", "", true), r("stick", "crafting_table", true)),
            v -> v == d ? "locked" : null,
            Set.of("smelt2"));
    var g = i.groups;
    test(g.size() == 4, "stations without aggregate");
    test(g.getFirst().rows().size() == 2, "duplicate viewer entry");
    test(g.getFirst().rows().getFirst().recipe() == b, "favorite first");
    test(g.getLast().icon().isEmpty() && g.getLast().label().equals("Закрыто"), "conceal station");
    test(g.getLast().rows().getFirst().reason() != null, "blocked entry");
    test(g.get(2).rows().size() == 2, "grid station canonicalization");
    test(i.open(null, "smelt", 1).page() == 1, "selected page");
    test(i.open(null, "blast", 1).station().equals("blast"), "preferred station");
    test(
        i.open(new StationIndex.Cursor("blast", 7), "smelt", 1).page() == 0, "clamp restored page");
    test(
        i.open(new StationIndex.Cursor("gone", 7), "smelt", 2).station().equals("furnace"),
        "stale cursor");
    test(
        new StationIndex(List.of(), v -> null, Set.of()).open(null, null, 2).page() == 0,
        "no recipes");
    var settings = new HashMap<String, Integer>();
    settings.put("w0", 20);
    settings.put("pickerRows", 3);
    var names = new HashSet<String>();
    for (int j = 0; j < 8; j++) {
      Palette71.apply(settings, j);
      test(names.add(Palette71.of(j).title()), "unique theme " + j);
      test(settings.get("w0") == 20 && settings.get("pickerRows") == 3, "preserve layout " + j);
      test(!settings.get("text").equals(settings.get("card")), "distinct foreground " + j);
    }
    test(
        Palette71.of(3).title().equals("МЭ • Кварц") && Palette71.of(3).back() == 0xbdcbd9,
        "official Quartz");
    var old = new HashMap<String, Integer>();
    Palette71.apply(old, 6);
    old.remove(Palette71.VERSION);
    old.put("theme", 3);
    old.put("w0", 19);
    var stock = new HashMap<>(old);
    Palette71.upgrade(stock);
    test(
        stock.get("theme") == 3 && stock.get("accent") == 0x164aac && stock.get("card") == 0xeff4fc,
        "ME defaults to Quartz");
    test(stock.get("w0") == 19, "layout survives migration");
    old.put("accent", 0xfab123);
    Palette71.upgrade(old);
    test(
        old.get("theme") == 6 && old.get("accent") == 0xfab123 && old.get("card") == 0x182127,
        "custom graphite preserved");
    var preview = new HashMap<>(stock);
    preview.remove(Palette71.VERSION);
    preview.put("theme", 6);
    preview.put("accent", 0x203781);
    Palette71.upgrade(preview);
    test(
        preview.get("theme") == 3 && preview.get("accent") == 0x203781, "edited preview preserved");
    for (int id = 0; id < Palette71.ALL.size(); id++) {
      var v = new HashMap<String, Integer>();
      Palette71.apply(v, id);
      var original = Map.copyOf(v);
      Palette71.upgrade(v);
      Palette71.upgrade(v);
      test(original.equals(v), "stable profile " + id);
    }
    test(Credit71.available(2, 0, 2, 2) == 2, "initial overlap");
    test(Credit71.available(0, 0, 2, 0) == 2, "manual deposit");
    test(Credit71.available(0, 2, 2, 0) == 2, "linked deposit");
    test(Credit71.available(1, 1, 2, 1) == 2, "partial withdrawal");
    test(Credit71.available(2, 0, 2, 2) == 2, "complete withdrawal");
    test(Credit71.available(3, 0, 2, 2) == 3, "additional ingot");
    test(Credit71.available(2, 0, 8, 0) == 10, "separate manual stock");
    test(Credit71.available(Long.MAX_VALUE, 4, 0, 0) == Long.MAX_VALUE, "saturating counts");
    for (int amount = 1; amount <= 100; amount++)
      for (int k = 0; k <= amount; k++)
        if (Credit71.available(k, amount - k, amount, k) != amount) throw new AssertionError();
    test(true, "5150 splits of the same stock");
  }
}
