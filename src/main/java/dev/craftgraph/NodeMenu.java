package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class NodeMenu extends Screen {
  final Screen parent;
  final TreeScreen t;
  final String key;
  final int atX, atY;
  final boolean mini;
  int x, y, w, h;
  final long opened = Options.clock();
  boolean counted = true, goal;
  EditBox input;

  record Action(String name, Runnable action) {}

  final List<Action> entries = new ArrayList<>();

  NodeMenu(Screen parent, TreeScreen t, String key, int x, int y) {
    super(Component.literal("Действия"));
    this.parent = parent;
    this.t = t;
    this.key = key;
    atX = x;
    atY = y;
    mini = parent instanceof Mini;
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void onClose() {
    if (mini) Mini.persist74();
    minecraft.setScreen(parent);
  }

  Planner.Plan plan() {
    return mini ? Tracker.plan : t.p;
  }

  void initList() {
    entries.clear();
    var p = plan();
    boolean selected = key.equals(t.selected);
    String id = p.node(key);
    entries.add(
        new Action(
            selected ? "Снять выделение" : "Выделить",
            () -> {
              t.selected = selected ? null : key;
              onClose();
            }));
    if (mini && !t.combined && key.equals(t.root))
      entries.add(new Action("Изменить количество цели", () -> {
        goal = true;
        ask(false);
      }));
    if (t.cards.containsKey(id)) {
      entries.add(
          new Action(
              t.edit.pins.containsKey(id) ? "Открепить положение" : "Закрепить положение",
              () -> {
                t.edit.pin(id);
                onClose();
              }));
    }
    if (p.steps.containsKey(id)) {
      boolean open = t.expanded.contains(id);
      entries.add(
          new Action(
              open ? "Свернуть ветвь" : "Раскрыть ветвь",
              () -> {
                t.toggle(id);
                onClose();
              }));
    }
    if (!p.steps.isEmpty())
      entries.add(
          new Action(
              "Раскрыть всё дерево",
              () -> {
                t.expand(true);
                onClose();
              }));
    if (!p.locked.containsKey(id)) {
      if ((p.steps.containsKey(id) || p.pending.contains(key)) && t.c.options(key).isEmpty())
        entries.add(
            new Action(
                "Считать исходным ресурсом",
                () -> {
                  if (mini && t.p == null) Orders.open(t, key, false);
                  t.choose(key, Planner.RAW);
                  Mini.dirty = true;
                  onClose();
                }));
      entries.add(new Action("Изменить рецепт", () -> Orders.open(t, key, true)));
      if (t.c.options(key).isEmpty() && p.need.containsKey(key) && Options.on("modern")) {
        entries.add(new Action("Пометить завершённым", () -> ask(true)));
        entries.add(new Action("Указать готовое количество", () -> ask(false)));
        if (Orders.progress(t).marked.containsKey(key)) {
          entries.add(new Action("Снять отметку", () -> apply(0)));
          var progress = Orders.progress(t);
          long credit = progress.marked.get(key);
          if (Math.min(credit, t.c.bag().getOrDefault(key, 0L))
              > progress.carried.getOrDefault(key, 0L))
            entries.add(
                new Action(
                    "Вернул из хранилища",
                    () -> {
                      counted = true;
                      apply(credit);
                    }));
        }
      }
    }
    if (p.steps.containsKey(id))
      entries.add(
          new Action(
              "Выровнять ветвь",
              () -> {
                t.align74(id);
                onClose();
              }));
    if (t.allOpen74())
      entries.add(
          new Action(
              "Свернуть всё дерево",
              () -> {
                t.expand(false);
                onClose();
              }));
    if (mini) entries.add(new Action("Показать в полном дереве", () -> Orders.open(t, key, false)));
  }

  protected void init() {
    initList();
    input = null;
    position();
  }

  void position() {
    w = Math.min(width - 6, input == null ? 203 : 257);
    h = input == null ? entries.size() * 19 + 8 : 126;
    x = Math.clamp(atX + 6, 2, width - w - 2);
    y = Math.clamp(atY, 2, height - h - 2);
  }

  long cap() {
    return Math.max(
        Orders.progress(t).marked.getOrDefault(key, 0L), plan().need.getOrDefault(key, 0L));
  }

  void ask(boolean auto) {
    Progress record = Orders.progress(t);
    long n = record.marked.getOrDefault(key, 0L),
        old = record.carried.getOrDefault(key, 0L),
        bag = t.c.bag().getOrDefault(key, 0L);
    long suggested = Math.min(cap(), Ledger.plus(n, Math.max(0, bag - old)));
    counted = auto || old > 0;
    input = new EditBox(font, 0, 0, 130, 16, Component.literal("Готово"));
    position();
    input.setPosition(x + 9, y + 43);
    input.setMaxLength(goal ? 7 : 19);
    input.setFilter(s -> s.matches("[0-9]*"));
    input.setValue("" + (goal ? t.count : auto ? suggested : n));
    addWidget(input);
    setFocused(input);
    input.setHighlightPos(0);
  }

  long quantity() {
    try {
      return Long.parseLong(input.getValue());
    } catch (Exception ex) {
      return -1;
    }
  }

  void apply(long n) {
    if (goal) {
      if (n > 0 && n <= 9999999) {
        t.amount.setValue(Long.toString(n));
        onClose();
      }
      return;
    }
    if (n >= 0 && n <= cap() && !plan().locked.containsKey(plan().node(key))) {
      Orders.record(t, key, n, counted);
      onClose();
    }
  }

  public void render(GuiGraphics g, int mx, int my, float dt) {
    if (plan() == null) {
      onClose();
      return;
    }
    parent.render(g, -200, -200, dt);
    g.pose().pushPose();
    g.pose().translate(0, Options.on("motion") ? -7 * (1 - Flow72.ease(opened, 140)) : 0, 370);
    B2.plate(g, x, y, w, h, 4, TEAL, DARK);
    if (input == null) {
      int top = y + 4;
      for (var a : entries) {
        if (mx >= x && mx < x + w && my >= top && my < top + 19)
          B2.title(g, x + 2, top, w - 4, 19, true);
        if (a.name.startsWith("Пометить")) Options.tick(g, x + 7, top + 8, 1, GREEN);
        else if (a.name.endsWith("положение")) Flow72.pin(g, x + 8, top + 4, TEAL);
        else B2.icon(g, Pixels71.action(a.name), x + 6, top + 3, TEAL);
        Mini.text(g, a.name, x + 24, top + 6, w - 28, INK);
        top += 19;
      }
    } else {
      long n = quantity(),
          bag = t.c.bag().getOrDefault(key, 0L),
          need = plan().need.getOrDefault(key, 0L);
      g.drawString(font, font.plainSubstrByWidth(t.c.name(key), w - 18), x + 9, y + 8, TEAL);
      g.drawString(font, "Нужно " + need + "  •  В инвентаре " + bag, x + 9, y + 20, INK);
      if (goal) {
        g.drawString(font, "Количество цели", x + 9, y + 31, MUTED);
        input.render(g, mx, my, dt);
        g.drawString(font, "Введите от 1 до 9999999", x + 9, y + 68, GOLD);
      } else {
        g.drawString(
            font,
            "Готово всего • ранее " + Orders.progress(t).marked.getOrDefault(key, 0L),
            x + 9,
            y + 31,
            MUTED);
        input.render(g, mx, my, dt);
        g.drawString(
            font, (counted ? "[+] " : "[ ] ") + "Включая предметы в инвентаре", x + 9, y + 66, TEAL);
        var estimate = new Progress();
        estimate.set(key, Math.max(0, n), bag, counted);
        var storage = new HashMap<String, Long>();
        StockClient.merge(t.c, storage);
        var combined =
            estimate.combined(Profiles.data.inventory ? Map.of(key, bag) : Map.of(), storage);

        g.drawString(
            font,
            n < 0 || n > cap()
                ? "Введите от 0 до " + cap()
                : "Останется изготовить " + Math.max(0, need - combined.getOrDefault(key, 0L)),
            x + 9,
            y + 82,
            GOLD);
      }
      B2.title(g, x + 6, y + 99, w / 2 - 8, 20, true);
      B2.title(g, x + w / 2 + 2, y + 99, w / 2 - 8, 20, false);
      g.drawString(font, "Применить", x + 15, y + 105, INK);
      g.drawString(font, "Отмена", x + w / 2 + 12, y + 105, INK);
    }
    g.pose().popPose();
  }

  public boolean mouseClicked(double a, double b, int button) {
    if (a < x || a >= x + w || b < y || b >= y + h) {
      onClose();
      return true;
    }
    if (input == null) {
      int i = (int) (b - y - 4) / 19;
      if (i >= 0 && i < entries.size()) entries.get(i).action.run();
      return true;
    }
    if (!goal && b >= y + 61 && b < y + 79) {
      counted = !counted;
      return true;
    }
    if (b >= y + 99) {
      if (a < x + w / 2) apply(quantity());
      else onClose();
      return true;
    }
    return super.mouseClicked(a, b, button);
  }

  public boolean keyPressed(int k, int s, int m) {
    if (k == 257 && input != null) {
      apply(quantity());
      return true;
    }
    return super.keyPressed(k, s, m);
  }
}
