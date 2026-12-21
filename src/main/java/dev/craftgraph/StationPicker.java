package dev.craftgraph;

import static dev.craftgraph.Planner.*;
import static dev.craftgraph.StationIndex.*;
import static dev.craftgraph.TreeScreen.*;
import static java.lang.Math.*;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

final class StationPicker {
  private final Map<String, Cursor> history = new HashMap<>();
  private final Map<List<Output>, String> failures = new IdentityHashMap<>();
  private StationIndex index;
  private int station, first;
  private String key, tip;

  void invalidate() {
    costs74.clear();
    index = null;
    failures.clear();
  }

  private String lock(TreeScreen t, Recipe r) {
    var direct = t.c.locked(r);
    return direct != null ? direct : t.p.locked.get(r.id());
  }

  private String preferred(TreeScreen t) {
    return key.equals(t.root) && t.initial != null ? t.initial.id() : t.c.preference(key);
  }

  private void tab(TreeScreen t, int n) {
    station = n;
    t.page = 0;
    history.put(key, new Cursor(index.groups.get(n).id(), 0));
  }

  private void favorite(TreeScreen t, Recipe r) {
    t.choose(key, r.id().equals(t.c.preference(key)) ? null : r.id());
    invalidate();
  }

  private void button(
      TreeScreen t,
      GuiGraphics g,
      int x,
      int y,
      int w,
      String text,
      boolean active,
      int mx,
      int my,
      Runnable action) {
    boolean over = mx >= x && mx < x + w && my >= y && my < y + 19;
    B2.title(g, x, y, w, 19, active || over);
    t.label(g, text, x + 4, y + 6, w - 8, INK);
    t.hit(x, y, w, 19, null, null, action, null);
  }

  void draw(TreeScreen t, GuiGraphics g, int mx, int my) {
    int w = min(t.width - 12, max(254, t.width * Options.get("pickerWidth") / 100)),
        x = (t.width - w) / 2,
        y = 7,
        h = t.height - y * 2;
    int room = h - 82;
    int per = max(1, min(4, min(Options.get("pickerRows"), room / 98)));
    if (index == null || !t.modal.equals(key)) {
      key = t.modal;
      index =
          new StationIndex(
              t.c.recipes(key),
              r -> lock(t, r),
              Options.on("starsFirst") ? Collections.singleton(t.c.preference(key)) : Set.of());
      var cursor =
          index.open(Options.on("rememberTab") ? history.get(key) : null, preferred(t), per);
      station = 0;
      for (int i = 0; i < index.groups.size(); i++)
        if (index.groups.get(i).id().equals(cursor.station())) station = i;
      first = station;
      t.page = cursor.page();
    }
    int rows = index.groups.isEmpty() ? 0 : min(per, index.groups.get(station).rows().size());
    h = min(h, 82 + max(1, rows) * 128);
    y = (t.height - h) / 2;
    room = h - 82;
    if (index.groups.size() == 1 && index.groups.getFirst().rows().size() == 1) {
      var row = index.groups.getFirst().rows().getFirst();
      int content = 80;
      if (row.reason() == null)
        try {
          content = row.recipe().grid() ? 63 : t.c.diagram(row.recipe()).height - 38;
        } catch (RuntimeException | LinkageError ignored) {
          content = 120;
        }
      h = min(h, 128 + content * Options.get("pickerScale") / 100);
      room = h - 82;
      y = (t.height - h) / 2;
    }
    t.hits.clear();
    tip = null;
    cost74 = null;
    g.pose().pushPose();
    try {
      g.pose().translate(0, 0, 240);
      g.fill(0, 0, t.width, t.height, (Options.get("veil") * 255 / 100 << 24) | (DARK & 0xffffff));
      B2.plate(g, x, y, w, h, 5, TEAL, DARK);
      t.icons.draw(g, key, x + 7, y + 6);
      t.label(g, t.c.name(key), x + 29, y + 10, w - 62, INK);
      button(t, g, x + w - 24, y + 4, 19, "×", false, mx, my, () -> t.modal = null);
      int pages = 1;
      if (index.groups.isEmpty()) {
        t.label(g, "Исходный ресурс • рецептов нет", x + 10, y + 42, w - 20, MUTED);
      } else {
        int count = index.groups.size(), visible = min(count, max(1, (w - 54) / 108));
        boolean arrows = count > visible;
        int left = x + (arrows ? 26 : 6), tw = (w - 2 * (left - x)) / visible;
        first = clamp(first, 0, count - visible);
        if (arrows) {
          button(t, g, x + 5, y + 29, 18, "‹", false, mx, my, () -> first = max(0, first - 1));
          button(
              t,
              g,
              x + w - 23,
              y + 29,
              18,
              "›",
              false,
              mx,
              my,
              () -> first = min(count - visible, first + 1));
        }
        for (int j = 0; j < visible; j++) {
          int i = j + first, xx = left + tw * j;
          var cat = index.groups.get(i);
          boolean over = mx >= xx && mx < xx + tw - 2 && my >= y + 27 && my < y + 49;
          B2.title(g, xx, y + 27, tw - 2, 22, station == i || over);
          if (cat.icon().isBlank())
            B2.icon(g, cat.id().equals("@closed") ? 18 : 10, xx + 4, y + 31, TEAL);
          else t.icons.draw(g, cat.icon(), xx + 3, y + 30);
          String label = cat.label().isBlank() ? t.c.name(cat.icon()) : cat.label();
          t.label(g, label, xx + 22, y + 34, tw - 28, INK);
          if (over) tip = label + " • " + cat.rows().size();
          t.hit(xx, y + 27, tw - 2, 22, null, null, () -> tab(t, i), null);
        }
        var group = index.groups.get(station);
        pages = (group.rows().size() + per - 1) / per;
        t.page = StationIndex.clamp(group, t.page, per);
        history.put(key, new Cursor(group.id(), t.page));
        int start = per * t.page;
        int step = room / min(per, group.rows().size());
        for (int i = start; i < min(start + per, group.rows().size()); i++) {
          var row = group.rows().get(i);
          card(t, g, row, x + 6, y + 53 + (i - start) * step, w - 12, step - 4, mx, my);
        }
      }
      int by = y + h - 24;
      button(t, g, x + 6, by, 18, "<", false, mx, my, () -> t.page = max(0, t.page - 1));
      t.label(g, (t.page + 1) + " / " + pages, x + 27, by + 6, 49, MUTED);
      final int last = pages - 1;
      button(t, g, x + 78, by, 18, ">", false, mx, my, () -> t.page = min(last, t.page + 1));
      if (!index.groups.isEmpty() && !t.p.locked.containsKey(t.p.node(key)))
        button(
            t,
            g,
            x + 100,
            by,
            max(47, w - 198),
            w >= 352 ? "Считать сырьём" : "Сырьё",
            RAW.equals(t.c.preference(key)),
            mx,
            my,
            () -> t.choose(key, RAW));
      button(
          t,
          g,
          x + w - 93,
          by,
          87,
          t.c.project.active ? "Из профиля" : "Сбросить",
          false,
          mx,
          my,
          () -> t.choose(key, null));
      if (cost74 != null && tip != null) {
        var details = new ArrayList<Component>();
        details.add(Component.literal(tip));
        details.addAll(cost74);
        g.renderComponentTooltip(Minecraft.getInstance().font, details, mx, my);
      } else if (tip != null)
        g.renderTooltip(Minecraft.getInstance().font, Component.literal(tip), mx, my);
      else if (cost74 != null)
        g.renderComponentTooltip(Minecraft.getInstance().font, cost74, mx, my);
    } finally {
      g.pose().popPose();
    }
  }

  final Map<String, List<Component>> costs74 = new HashMap<>();
  List<Component> cost74;

  List<Component> estimate74(TreeScreen t, Recipe recipe) {
    var lines = new ArrayList<Component>();
    try {
      long n = t.p.need.getOrDefault(key, 1L);
      var book = t.book73();
      Book trial =
          new Book() {
            public String preference(String k) {
              return k.equals(key) ? recipe.id() : book.preference(k);
            }

            public List<Recipe> recipes(String k) {
              return book.recipes(k);
            }

            public String locked(Recipe r) {
              return book.locked(r);
            }

            public String unavailable(String k) {
              return book.unavailable(k);
            }

            public List<String> options(String k) {
              return book.options(k);
            }
          };
      Plan all = Planner.solve(trial, key, n, Map.of());
      if (!all.locked.isEmpty()) return List.of(Component.literal("Часть этапов закрыта"));
      Plan left = Planner.solve(trial, key, n, Tracker.available(t));
      if (!left.locked.isEmpty()) return List.of(Component.literal("Часть этапов закрыта"));
      if (!all.cycles.isEmpty() || !left.cycles.isEmpty())
        return List.of(Component.literal("Ошибка: бесконечный цикл"));
      lines.add(Component.literal("§bНа " + n + " • сырьё / не хватает"));
      if (!all.pending.isEmpty() || !left.pending.isEmpty())
        lines.add(Component.literal("§6Нужно выбрать рецепты"));
      if (!all.random.isEmpty()) lines.add(Component.literal("§6При успехе • без гарантии"));
      var keys = new LinkedHashSet<>(all.raw.keySet());
      keys.addAll(left.raw.keySet());
      for (String k : keys) {
        if (lines.size() >= 12) {
          lines.add(Component.literal("…"));
          break;
        }
        long missing = left.raw.getOrDefault(k, 0L);
        lines.add(
            Component.literal(
                t.c.name(k)
                    + "  "
                    + t.c.unit(k, all.raw.getOrDefault(k, 0L))
                    + " / "
                    + (missing > 0 ? "§c" : "§a")
                    + t.c.unit(k, missing)));
      }
    } catch (RuntimeException e) {
      return List.of(Component.literal("Расчёт недоступен"));
    }
    return lines;
  }

  private void card(
      TreeScreen t, GuiGraphics g, Row row, int x, int y, int w, int h, int mx, int my) {
    var r = row.recipe();
    boolean over = mx >= x && mx < x + w && my >= y && my < y + h,
        selected = r.id().equals(preferred(t));
    String reason = lock(t, r);
    if (row.reason() != null || reason != null) {
      B2.plate(g, x, y, w, h, 3, EDGE, PAPER);
      for (int a = 5; a < w - 5; a += 6) {
        int d = 4 + (int) ((h - 10) * (double) a / w);
        g.fill(x + a, y + d, x + a + 4, y + d + 3, MUTED);
        g.fill(x + a, y + h - d - 3, x + a + 4, y + h - d, MUTED);
      }
      B2.plate(g, x + w / 2 - 12, y + h / 2 - 12, 24, 24, 3, GOLD, DARK);
      B2.icon(g, 18, x + w / 2 - 6, y + h / 2 - 6, GOLD);
      if (over) tip = "Закрыто • " + (reason == null ? row.reason() : reason);
      return;
    }
    if (over && Options.on("previewCost"))
      cost74 = costs74.computeIfAbsent(r.id(), unused -> estimate74(t, r));
    B2.plate(g, x, y, w, h, 4, selected || over ? TEAL : EDGE, PAPER);
    if (over || selected)
      g.fill(x + 2, y + 2, x + w - 2, y + 20, Palette71.mix(PAPER, B2.active, selected ? 55 : 33));
    if (!r.station().isBlank()) t.icons.draw(g, r.station(), x + 4, y + 3);
    String caption = r.method();
    if (Options.on("ingredients") && r.inputs().size() == 1)
      caption += " • " + t.c.name(r.inputs().getFirst().key());
    t.label(g, caption, x + 24, y + 7, w - 116, INK);
    if (selected) t.label(g, "Выбрано", x + w - 79, y + 7, 53, TEAL);
    boolean star = r.id().equals(t.c.preference(key));
    B2.icon(g, 17, x + w - 19, y + 4, star ? GOLD : MUTED);
    t.hit(
        x,
        y,
        w,
        h,
        null,
        null,
        () -> {
          if (lock(t, r) == null) t.choose(key, r.id());
        },
        null);
    t.hit(x + w - 24, y, 24, 20, null, null, () -> favorite(t, r), null);
    if (over && mx >= x + w - 24 && my < y + 20)
      tip = star ? "Убрать из избранного" : "В избранное";
    if (failures.containsKey(r.outputs())) {
      t.label(g, "Схема недоступна", x + 10, y + 27, w - 20, GOLD);
      return;
    }
    int prior = t.hits.size(), area = t.area;
    double dx = t.dx, dy = t.dy, z = t.zoom;
    g.pose().pushPose();
    g.enableScissor(x + 2, y + 20, x + w - 2, y + h - 2);
    try {
      var d = r.grid() ? null : t.c.diagram(r);
      int dw =
          d == null
              ? (r.outputs().stream().anyMatch(o -> o.chance() < 1) ? 149 : 114)
                  + 57 * max(0, (r.outputs().size() - 1) / 3)
              : d.width;
      int dh = d == null ? 63 : d.height - 38;
      float scale = min(Options.get("pickerScale") * .01f, min((w - 10f) / dw, (h - 24f) / dh));
      t.dx = x + (w - dw * scale) / 2;
      t.dy = y + 20 + (h - 20 - dh * scale) / 2;
      t.zoom = scale;
      t.area = t.width;
      g.pose().translate(t.dx, t.dy, 0);
      g.pose().scale(scale, scale, 1);
      var a = new Card(r.id(), key, 0, -16, dw, dh + 36);
      if (d != null) d.draw(t, g, a, r);
      else {
        for (int j = 0; j < 9; j++) t.slot(g, (j % 3) * 21, (j / 3) * 21);
        for (var in : r.inputs())
          if (in.cell() >= 0 && in.cell() < 9)
            t.stack(
                g,
                a,
                (in.cell() % 3) * 21,
                (in.cell() / 3) * 21,
                in.key(),
                in.count(),
                in.tool() ? "Катализатор" : null,
                null);
        B2.flow(g, 65, 30, 18);
        for (int b = 0; b < 5; b++) g.fill(83 - b, 30 - b, 84 - b, 32 + b, TEAL);
        for (int j = 0; j < r.outputs().size(); j++) {
          var o = r.outputs().get(j);
          int ox = 90 + 57 * (j / 3),
              oy = (j % 3) * 21 + (3 - min(3, r.outputs().size() - 3 * (j / 3))) * 10;
          t.stack(
              g,
              a,
              ox,
              oy,
              o.key(),
              o.count(),
              o.chance() < 0
                  ? "Предмет крафтится с шансом, точный шанс неизвестен"
                  : o.chance() < 1 ? t.chance(o.chance()) : null,
              null);
          if (o.chance() < 1) t.label(g, t.chance(o.chance()), ox + 20, oy + 6, 36, GOLD);
        }
      }
      if (over && Options.on("pickerTip"))
        for (int j = prior; j < t.hits.size(); j++) {
          var hit = t.hits.get(j);
          if (hit.contains(mx, my))
            tip =
                (hit.key() == null ? "" : t.c.name(hit.key()))
                    + (hit.hint() == null ? "" : " " + hit.hint());
        }
    } catch (RuntimeException | LinkageError ex) {
      failures.put(r.outputs(), r.id());
      Client.LOG.warn("CraftGraph recipe preview {}", r.id(), ex);
    } finally {
      t.zoom = z;
      t.dx = dx;
      t.dy = dy;
      t.area = area;
      t.hits.subList(prior, t.hits.size()).clear();
      g.disableScissor();
      g.pose().popPose();
    }
  }
}
