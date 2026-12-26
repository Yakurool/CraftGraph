package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;
import static java.lang.Math.*;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class StockMenu extends Screen {
  final TreeScreen tree;
  int scroll;
  boolean confirm;
  int mx, my;
  String tip;
  final List<Hit> actions = new ArrayList<>();

  StockMenu(TreeScreen owner) {
    super(Component.literal("Склад и HUD"));
    tree = owner;
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void onClose() {
    if (tree != null && tree.tabs.isEmpty()) minecraft.setScreen(null);
    else minecraft.setScreen(tree);
  }

  void button(
      GuiGraphics g,
      int x,
      int y,
      int w,
      String name,
      boolean active,
      String hint,
      Runnable action) {
    boolean over = mx >= x && mx < x + w && my >= y && my < y + 20;
    B2.title(g, x, y, w, 20, active || over);
    String t = font.plainSubstrByWidth(name, w - 8);
    g.drawString(font, t, x + (w - font.width(t)) / 2, y + 6, action == null ? MUTED : INK);
    if (over) tip = hint;
    actions.add(new Hit(x, y, w, 20, null, null, action, null));
  }

  void line(GuiGraphics g, String s, int x, int y, int w, int c) {
    g.drawString(font, font.plainSubstrByWidth(s, w), x, y, c);
  }

  void save() {
    Profiles.save();
    Tracker.update(true);
  }

  public void render(GuiGraphics g, int a, int b, float dt) {
    mx = a;
    my = b;
    actions.clear();
    tip = null;
    var pref = Profiles.data;
    int w = min(392, width - 12),
        h = min(334, height - 10),
        x = (width - w) / 2,
        y = (height - h) / 2;
    g.fill(0, 0, width, height, DARK);
    if (tree != null) tree.grid(g, 0, 0, width, height, 0, 0, 1.3);
    if (width > w + 242 && Tracker.target != null && pref.x < 0 && pref.scale <= 100) {
      x = (pref.corner & 1) != 0 ? (width - w - 212) / 2 : (width - w + 212) / 2;
      if (Options.on("modern")) Mini.draw(g, -1, -1, false);
      else Tracker.draw(g, true);
    }
    B2.plate(g, x, y, w, h, 6, B2.LINE, DARK);
    B2.title(g, x + 4, y + 4, w - 8, 20, true);
    B2.icon(g, 7, x + 12, y + 7, INK);
    line(g, "Хранилища и HUD", x + 33, y + 10, w - 70, INK);
    button(g, x + w - 26, y + 4, 22, "×", false, "Вернуться", this::onClose);
    int half = (w - 20) / 2;
    button(
        g,
        x + 8,
        y + 30,
        half,
        pref.inventory ? "Инвентарь • вкл" : "Инвентарь • выкл",
        pref.inventory,
        "Основные 36 ячеек игрока",
        () -> {
          pref.inventory = !pref.inventory;
          save();
        });
    boolean available = StockClient.ready && StockClient.allowed;
    String[] modes = {"Выключен", "Вручную", "Авто"};
    button(
        g,
        x + 12 + half,
        y + 30,
        half,
        "Склад • " + modes[StockClient.mode],
        StockClient.valid(),
        "Выкл → вручную → авто",
        !available
            ? null
            : () -> {
              int next = (StockClient.mode + 1) % (StockClient.automatic ? 3 : 2);
              confirm = false;
              StockClient.send(next);
            });
    String status =
        !StockClient.supported()
            ? "На сервере нет поддержки хранилищ"
            : !StockClient.ready
                ? "Ожидание ответа сервера"
                : !StockClient.allowed
                    ? "Учёт отключён сервером"
                    : StockClient.mode == 0
                        ? "Выберите режим учёта хранилищ"
                        : StockClient.mode == 1
                            ? "Нажмите «+ Хранилище» над открытым сундуком"
                            : "Учитываются открытые вами контейнеры рядом";
    line(g, status, x + 10, y + 57, w - 20, TEAL);
    int third = (w - 24) / 3;
    boolean same = tree != null && Tracker.pins.contains(tree) && tree == Tracker.target;
    button(
        g,
        x + 8,
        y + 72,
        half,
        tree == null || same
            ? "Снять все цели"
            : Tracker.pins.isEmpty() ? "Закрепить на HUD" : "Заменить цели",
        same,
        tree == null || same
            ? "Убрать все цели с HUD"
            : tree.combined ? "Отслеживать весь проект" : "Отслеживать текущую вкладку",
        tree == null && Tracker.target == null
            ? null
            : () -> {
              if (tree == null || same) {
                Tracker.stop();
                Pin71.remember();
              } else Tracker.pin(tree);
            });
    button(
        g,
        x + 12 + half,
        y + 72,
        half,
        pref.hud ? "HUD • показан" : "HUD • скрыт",
        pref.hud,
        "Показать или скрыть панель в игре",
        () -> {
          pref.hud = !pref.hud;
          save();
        });
    button(
        g,
        x + 8,
        y + 96,
        third,
        HudRows.PRESETS[pref.preset],
        true,
        "Переключить пресет HUD",
        () -> {
          pref.preset = (pref.preset + 1) % 6;
          save();
        });
    button(
        g,
        x + 12 + third,
        y + 96,
        third,
        new String[] {"Слева вверху", "Справа вверху", "Слева внизу", "Справа внизу"}[pref.corner],
        false,
        "Переместить HUD",
        () -> {
          pref.x = pref.y = -1;
          pref.corner = (pref.corner + 1) % 4;
          save();
        });
    button(
        g,
        x + 16 + 2 * third,
        y + 96,
        third,
        "Строк • " + pref.rows,
        false,
        "От 2 до 12 строк",
        () -> {
          pref.rows = pref.rows >= 12 ? 2 : pref.rows + 1;
          save();
        });
    line(g, "Цель • " + Tracker.title(), x + 10, y + 124, w - 20, INK);
    int n = max(0, (h - 228) / 17);
    button(
        g,
        x + 8,
        y + h - 69,
        third,
        "Настроить HUD",
        false,
        "Масштаб, прозрачность, перемещение",
        () -> minecraft.setScreen(Mini.active() ? new Mini(this) : new HudEdit(this)));
    button(
        g,
        x + 12 + third,
        y + h - 69,
        third,
        "Цели HUD • " + Tracker.pins.size(),
        false,
        "Выбрать цель для показа на HUD",
        () -> minecraft.setScreen(new QueueMenu(this)));
    boolean pinned = tree != null && Tracker.pins.contains(tree);
    button(
        g,
        x + 16 + 2 * third,
        y + h - 69,
        third,
        pinned ? "Убрать цель" : "+ Ещё цель",
        pinned,
        "До четырёх целей. Общий проект заменяет его отдельные вкладки",
        tree == null
            ? null
            : pinned
                ? () -> Tracker.remove(tree)
                : Tracker.pins.size() >= 4 ? null : () -> Tracker.add(tree));
    String counts =
        "Доступно • "
            + StockClient.active
            + " / "
            + StockClient.sources.size()
            + "   Лимит • "
            + StockClient.limit;
    line(
        g,
        StockClient.partial ? "Переданы не все предметы" : counts,
        x + 10,
        y + 141,
        w - 22,
        StockClient.partial ? GOLD : TEAL);
    scroll = min(scroll, max(0, StockClient.sources.size() - n));
    for (int i = 0; i < n && i + scroll < StockClient.sources.size(); i++) {
      var source = StockClient.sources.get(i + scroll);
      int yy = y + 155 + i * 17;
      int ix = i + scroll;
      if (mx >= x + 7 && mx < x + w - 7 && my >= yy && my < yy + 16)
        tip =
            switch (source.reason()) {
              case "duplicate" -> "Этот запас уже учтён. ЛКМ • выбрать эту точку доступа";
              case "overlap" -> "Возможен двойной учёт через МЭ-сеть. ЛКМ • поставить первым";
              case "exclusive" -> "Не удалось сверить состав сети. Считаем отдельно";
              default ->
                  source.active()
                      ? "ЛКМ • расходовать запасы отсюда в первую очередь"
                      : "Проверьте расстояние, питание и доступ. Откройте хранилище снова";
            };
      actions.add(new Hit(x + 7, yy, w - 14, 16, null, null, () -> StockClient.first(ix), null));
      g.fill(x + 8, yy, x + w - 8, yy + 16, PAPER);
      line(
          g,
          (ix == 0 ? "1. " : "") + source.name() + "   " + source.pos(),
          x + 13,
          yy + 4,
          w - 113,
          INK);
      line(
          g,
          source.active()
              ? "В расчёте"
              : source.excluded()
                  ? ("duplicate".equals(source.reason()) ? "Повтор" : "Раздельно")
                  : "Недоступно",
          x + w - 91,
          yy + 4,
          80,
          source.active() ? GREEN : GOLD);
    }
    if (n > 0 && StockClient.sources.isEmpty())
      line(g, "Нет подключённых хранилищ", x + 10, y + 161, w - 20, MUTED);
    button(
        g,
        x + 8,
        y + h - 45,
        half,
        "Обновить",
        false,
        "Повторно проверить доступ",
        available ? () -> StockClient.send(StockWire.REFRESH) : null);
    button(
        g,
        x + 12 + half,
        y + h - 45,
        half,
        confirm ? "Подтвердить сброс" : "Сбросить привязки",
        false,
        "Удалить привязки во всех измерениях мира",
        !available
            ? null
            : () -> {
              if (confirm) StockClient.send(StockWire.RESET);
              confirm = !confirm;
            });
    line(g, "ЛКМ по источнику • приоритет    Радиус • 8 м", x + 10, y + h - 19, w - 20, MUTED);
    if (tip != null) g.renderTooltip(font, Component.literal(tip), mx, my);
  }

  public boolean mouseClicked(double x, double y, int b) {
    for (Hit hit : actions)
      if (hit.contains(x, y)) {
        if (b == 0 && hit.left() != null) hit.left().run();
        return true;
      }
    return true;
  }

  public boolean mouseScrolled(double x, double y, double horizontal, double delta) {
    scroll = max(0, scroll - (int) signum(delta));
    return true;
  }
}
