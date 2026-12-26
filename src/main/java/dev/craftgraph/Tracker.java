package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

final class Tracker {
  // The interactive view follows the open tab. Only the legacy list follows the pin queue.
  static TreeScreen target, activeTab;
  static Planner.Plan plan, baseline;
  static HudRows.View view;
  static Map<String, Long> previous = Map.of();
  static String error = "";
  static int last;

  static final List<TreeScreen> pins = new ArrayList<>();
  static final Map<TreeScreen, Planner.Plan> plans = new IdentityHashMap<>();
  static final Map<TreeScreen, HudRows.View> views = new IdentityHashMap<>();
  static int bx, by, bw, bh;

  static void stop() {
    activeTab = null;
    pins.clear();
    plans.clear();
    views.clear();
    target = null;
    baseline = null;
    Mini.clear();
    view = null;
    plan = null;
    previous = Map.of();
    error = "";
  }

  static void follow(TreeScreen t) {
    activeTab = t;
    update(true);
  }

  static void clearPins() {
    pins.clear();
    Profiles.data.savedPins.remove(Profiles.world());
    Profiles.save();
    update(true);
  }

  static boolean tracks(TreeScreen t) {
    return target == t || pins.contains(t);
  }

  static List<TreeScreen> visibleGoals() {
    var goals = new ArrayList<>(pins);
    if (target != null) {
      goals.remove(target);
      goals.addFirst(target);
    }
    return goals;
  }

  static void pin(TreeScreen t) {
    pins.clear();
    add(t);
  }

  static void add(TreeScreen t) {
    pins.removeIf(other -> other == t || other.tabs == t.tabs && (other.combined || t.combined));
    if (pins.size() >= 4) return;
    pins.add(t);
    if (!Options.on("modern")) {
      Profiles.data.hud = true;
      Profiles.save();
    }
    update(true);
  }

  static void remove(TreeScreen t) {
    pins.remove(t);
    if (pins.isEmpty()) {
      clearPins();
      return;
    }
    update(true);
  }

  static void promote(TreeScreen t) {
    if (pins.remove(t)) {
      pins.addFirst(t);
      update(true);
    }
  }

  static String title() {
    return title(target);
  }

  static String title(TreeScreen t) {
    if (t == null) return "Нет цели";
    return t.combined
        ? (t.c.project.name.isBlank() ? "Проект" : t.c.project.name)
        : t.c.name(t.root);
  }

  static Map<String, Long> available(TreeScreen t) {
    return Orders.interactive(t) ? Orders.inventory(t) : t.c.inventory();
  }

  static void update(boolean force) {
    if (pins.removeIf(t -> t.tabs.isEmpty() || !t.combined && !t.tabs.contains(t))) force = true;
    if (activeTab != null && (activeTab.tabs.isEmpty()
        || !activeTab.combined && !activeTab.tabs.contains(activeTab))) activeTab = null;
    TreeScreen next = Mirror75.target(Options.on("modern"), activeTab, pins);
    if (next != target) {
      target = next;
      Mini.clear();
      force = true;
    }
    if (target == null) {
      baseline = plan = null;
      view = null;
      previous = Map.of();
      plans.clear();
      views.clear();
      if (force) {
        updatePinnedRows();
        Pin71.remember();
      }
      return;
    }
    var goals = Options.on("modern") ? List.of(target) : visibleGoals();
    try {
      var stock = Orders.interactive(target) ? Orders.inventory(target) : target.c.inventory();
      if (force
          || plan == null
          || !previous.equals(stock)
          || StockClient.ticks - last >= Options.get("refresh")) {
        previous = stock;
        last = StockClient.ticks;
        plans.keySet().retainAll(pins);
        views.keySet().retainAll(pins);
        error = "";
        baseline = target.planCache.solve(target, Map.of(), true);
        for (var t : goals) plans.put(t, Orders.visual(t, t == target ? stock : available(t)));
      }
      for (var t : goals) {
        var v =
            HudRows.make(
                plans.get(t),
                Profiles.data.preset,
                t.c.incomplete
                    || StockClient.mode != 0 && (!StockClient.valid() || StockClient.partial));
        if (Profiles.data.hideDone)
          v =
              new HudRows.View(
                  v.ready(),
                  v.goals(),
                  v.percent(),
                  v.uncertain(),
                  v.lines().stream()
                      .filter(r -> r.kind() != 3 || r.quantity() < r.total())
                      .toList());
        views.put(t, v);
      }
      plan = plans.get(target);
      view = views.get(target);
      if (force && Options.on("modern")) updatePinnedRows();
      if (force) Pin71.remember();
    } catch (RuntimeException | LinkageError ex) {
      if (error.isEmpty()) Client.LOG.warn("CraftGraph HUD", ex);
      error = "Не удалось обновить HUD";
      plan = null;
      view = null;
      views.clear();
    }
  }

  static void updatePinnedRows() {
    for (var pin : pins) {
      if (pin == target) continue;
      try {
        var pinned = Orders.visual(pin, available(pin));
        plans.put(pin, pinned);
        views.put(pin, HudRows.make(pinned, Profiles.data.preset, pin.c.incomplete));
      } catch (RuntimeException | LinkageError ex) {
        Client.LOG.warn("CraftGraph pinned goal", ex);
      }
    }
  }

  static void draw(GuiGraphics g, boolean preview) {
    var prefs = Profiles.data;
    if (target == null || (!prefs.hud && !preview)) return;
    var font = Minecraft.getInstance().font;
    float scale = Math.min(prefs.scale / 100f, Math.min(g.guiWidth() / 220f, g.guiHeight() / 180f));
    int sw = (int) (g.guiWidth() / scale),
        sh = (int) (g.guiHeight() / scale),
        w = Math.min(202, sw - 14);
    if (view == null) {
      g.drawString(font, error, 8, 8, RED);
      return;
    }
    List<TreeScreen> visible =
        visibleGoals().stream().filter(t -> !prefs.hideDone || views.get(t).percent() < 100).toList();
    if (visible.isEmpty()) {
      if (!preview) return;
      visible = visibleGoals();
    }
    TreeScreen target = visible.getFirst();
    var plan = plans.get(target);
    var view = views.get(target);
    int extras = visible.size() - 1;
    int rows =
        Math.min(
            view.lines().size(), Math.min(prefs.rows, Math.max(0, (sh - 121 - extras * 18) / 18)));
    int hidden = view.lines().size() - rows;
    int h = 60 + (rows + extras) * 18 + (hidden > 0 ? 12 : 0);
    int x = (prefs.corner & 1) != 0 ? sw - w - 8 : 8;
    int y = prefs.corner < 2 ? 9 : Math.max(6, sh - h - 50);
    if (prefs.x >= 0) x = (sw - w) * prefs.x / 10000;
    if (prefs.y >= 0) y = (sh - h) * prefs.y / 10000;
    x = Math.clamp(x, 0, Math.max(0, sw - w));
    y = Math.clamp(y, 0, Math.max(0, sh - h));
    bx = Math.round(x * scale);
    by = Math.round(y * scale);
    bw = Math.round(w * scale);
    bh = Math.round(h * scale);
    g.pose().pushPose();
    g.pose().scale(scale, scale, 1);
    try {
      B2.plate(g, x, y, w, h, 4, EDGE, (prefs.opacity * 255 / 100 << 24) | (DARK & 0xffffff));
      B2.title(g, x + 2, y + 2, w - 4, 20, true);
      target.icons.draw(g, plan.goals.keySet().iterator().next(), x + 6, y + 4);
      String pct = view.percent() + " %";
      g.drawString(
          font,
          font.plainSubstrByWidth(title(target), w - 42 - font.width(pct)),
          x + 26,
          y + 8,
          INK);
      g.drawString(font, pct, x + w - 8 - font.width(pct), y + 8, INK);
      g.fill(x + 6, y + 25, x + w - 6, y + 28, B2.header);
      g.fill(
          x + 6,
          y + 25,
          x + 6 + (w - 12) * view.percent() / 100,
          y + 28,
          view.percent() == 100 ? GREEN : TEAL);
      String label =
          switch (prefs.preset) {
            case 1 -> "Не хватает";
            case 2 -> "Запуски";
            case 3 -> "Собрано";
            case 4 -> "Из запасов";
            case 5 -> "Сводка";
            default -> "Цели";
          };
      String info = label + "  •  Готово " + view.ready() + "/" + view.goals();
      g.drawString(font, font.plainSubstrByWidth(info, w - 12), x + 7, y + 33, TEAL);
      int yy = y + 46;
      for (int j = 1; j < visible.size(); j++) {
        var t = visible.get(j);
        var v = views.get(t);
        t.icons.draw(g, plans.get(t).goals.keySet().iterator().next(), x + 7, yy);
        String amount = v.percent() + " %";
        g.drawString(font, font.plainSubstrByWidth(title(t), w - 70), x + 27, yy + 4, INK);
        g.drawString(
            font, amount, x + w - 8 - font.width(amount), yy + 4, v.uncertain() ? GOLD : TEAL);
        yy += 18;
      }
      for (int i = 0; i < rows; i++) {
        var r = view.lines().get(i);
        if ((i & 1) == 0)
          g.fill(
              x + 5,
              yy - 1,
              x + w - 5,
              yy + 16,
              (prefs.opacity * 95 / 100 << 24) | (PAPER & 0xffffff));
        target.icons.draw(g, r.key(), x + 7, yy);
        String amount =
            switch (r.kind()) {
              case 3 -> r.quantity() + "/" + target.c.unit(r.key(), r.total());
              case 2 -> "×" + r.quantity();
              case 4 -> "+" + target.c.unit(r.key(), r.quantity());
              default -> "−" + target.c.unit(r.key(), r.quantity());
            };
        int space = font.width(amount);
        g.drawString(
            font,
            font.plainSubstrByWidth(target.c.name(r.key()), Math.max(0, w - 39 - space)),
            x + 27,
            yy + 4,
            INK);
        g.drawString(
            font,
            amount,
            x + w - 8 - space,
            yy + 4,
            r.kind() == 1
                ? GOLD
                : r.kind() == 2 ? TEAL : r.kind() == 4 || r.quantity() == r.total() ? GREEN : INK);
        yy += 18;
      }
      if (hidden > 0) {
        g.drawString(font, "Ещё позиций • " + hidden, x + 8, yy, MUTED);
        yy += 12;
      }
      String hint;
      if (!plan.cycles.isEmpty()) hint = "Ошибка: бесконечный цикл";
      else if (!plan.locked.isEmpty()) hint = "Закрыто этапов • " + plan.locked.size();
      else if (!plan.pending.isEmpty()) hint = "Выберите рецепты • " + plan.pending.size();
      else if (!plan.random.isEmpty()) hint = "Расчёт при успехе";
      else if (view.uncertain()) hint = "Неполные данные";
      else if (view.percent() == 100) hint = "Все цели собраны";
      else if (!prefs.inventory && !StockClient.valid()) hint = "Учёт запасов выключен";
      else hint = "Сырьё • " + plan.raw.size() + "   Склад • " + StockClient.active;
      g.drawString(
          font,
          font.plainSubstrByWidth(hint, w - 15),
          x + 7,
          yy + 1,
          view.uncertain() ? GOLD : view.percent() == 100 ? GREEN : MUTED);
    } finally {
      g.pose().popPose();
    }
  }
}
