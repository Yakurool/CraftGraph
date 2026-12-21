package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;
import static java.lang.Math.*;

import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class ProjectMenu extends Screen {
  final TreeScreen tree;
  final Project project;
  EditBox title;
  int x, y, w, h, scroll, visible;
  boolean exchange;
  String message = "";
  String tooltip;
  Project.Entry pending;
  final List<Project.Entry> entries = new ArrayList<>();
  final List<Hit> actions = new ArrayList<>();

  ProjectMenu(TreeScreen t) {
    super(Component.literal("Проекты CraftGraph"));
    tree = t;
    project = tree.c.project;
  }

  protected void init() {
    w = min(472, width - 12);
    h = min(372, height - 10);
    x = (width - w) / 2;
    y = (height - h) / 2;
    String initial =
        title != null
            ? title.getValue()
            : project.name.isBlank() ? tree.c.name(tree.root) : project.name;
    title = new EditBox(font, x + 10, y + 32, w - 20, 18, Component.literal("Имя проекта"));
    title.setMaxLength(48);
    title.setValue(initial);
    addWidget(title);
    visible = max(1, (h - 170) / 25);
    list();
  }

  public boolean isPauseScreen() {
    return false;
  }

  void list() {
    entries.clear();
    pending = null;
    int invalid = 0;
    try {
      var dir = Project.directory(exchange);
      Files.createDirectories(dir);
      try (var stream = Files.newDirectoryStream(dir, "*.json")) {
        for (Path path : stream) {
          try {
            entries.add(new Project.Entry(path, Project.read(path)));
          } catch (Exception | StackOverflowError e) {
            invalid++;
          }
        }
      }
      entries.sort(
          Comparator.comparing((Project.Entry e) -> !e.doc().favorite())
              .thenComparing(e -> e.doc().name(), String.CASE_INSENSITIVE_ORDER));
      scroll = min(scroll, max(0, entries.size() - visible));
      if (invalid > 0) message = "Не удалось прочитать файлов • " + invalid;
    } catch (Exception e) {
      message = "Папка недоступна";
    }
  }

  void save(boolean portable, boolean copy) {
    if (title.getValue().isBlank()) {
      message = "Введите название проекта";
      return;
    }
    try {
      project.save(tree, title.getValue(), portable, copy);
      message = portable ? "JSON • screenshots/craftgraph/projects" : "Сохранено • " + project.name;
      list();
    } catch (Exception e) {
      message = "Не удалось записать проект";
      Client.LOG.warn("CraftGraph project save", e);
    }
  }

  void open(Project.Entry e) {
    if (pending != e) {
      pending = e;
      message = "Повторите нажатие для замены открытых вкладок";
      return;
    }
    try {
      TreeScreen board = Project.restore(tree, e, exchange);
      minecraft.setScreen(board);
      board.notice =
          exchange
              ? "Импортировано • Ctrl+S для сохранения"
              : "Открыт проект • " + board.c.project.name;
    } catch (Exception | StackOverflowError ex) {
      message = "Не удалось открыть • проверьте моды и содержимое JSON";
      pending = null;
    }
  }

  void action(
      GuiGraphics g,
      int mx,
      int my,
      int left,
      int top,
      int size,
      String name,
      String hint,
      boolean active,
      Runnable fn) {
    boolean over = mx >= left && mx < left + size && my >= top && my < top + 20;
    B2.title(g, left, top, size, 20, active || over);
    String s = font.plainSubstrByWidth(name, size - 5);
    g.drawString(font, s, left + (size - font.width(s)) / 2, top + 6, INK);
    if (over) tooltip = hint;
    actions.add(new Hit(left, top, size, 20, null, null, fn, null));
  }

  void item(GuiGraphics g, String text, int l, int top, int size, int color) {
    g.drawString(font, font.plainSubstrByWidth(text, max(0, size)), l, top, color);
  }

  public void render(GuiGraphics g, int mx, int my, float dt) {
    actions.clear();
    tooltip = null;
    g.fill(0, 0, width, height, DARK);
    tree.grid(g, 0, 0, width, height, 0, 0, 1.3);
    B2.plate(g, x, y, w, h, 6, B2.LINE, DARK);
    B2.title(g, x + 4, y + 4, w - 8, 20, true);
    B2.icon(g, 6, x + 12, y + 7, INK);
    item(g, "Проекты   /   Вкладок • " + tree.tabs.size(), x + 34, y + 10, w - 72, INK);
    action(g, mx, my, x + w - 26, y + 4, 22, "×", "Вернуться к дереву", false, this::onClose);
    title.render(g, mx, my, dt);
    int piece = (w - 20) / 3;
    action(
        g,
        mx,
        my,
        x + 8,
        y + 55,
        piece,
        "Сохранить",
        "Записать вкладки, количества, выбор и раскладку",
        true,
        () -> save(false, false));
    action(
        g,
        mx,
        my,
        x + 10 + piece,
        y + 55,
        piece,
        "Создать копию",
        "Сохранить под новым именем отдельной копией",
        false,
        () -> save(false, true));
    action(
        g,
        mx,
        my,
        x + 12 + 2 * piece,
        y + 55,
        piece,
        "Экспорт JSON",
        "Папка screenshots/craftgraph/projects",
        false,
        () -> save(true, false));
    int half = (w - 18) / 2;
    action(
        g,
        mx,
        my,
        x + 8,
        y + 82,
        half,
        "Мои проекты",
        "Избранные проекты идут первыми",
        !exchange,
        () -> {
          exchange = false;
          scroll = 0;
          message = "";
          list();
        });
    action(
        g,
        mx,
        my,
        x + 10 + half,
        y + 82,
        half,
        "Импорт JSON",
        "Файлы из screenshots/craftgraph/projects",
        exchange,
        () -> {
          exchange = true;
          scroll = 0;
          message = "";
          list();
        });
    if (entries.isEmpty())
      item(
          g,
          exchange
              ? "Положите JSON в screenshots/craftgraph/projects"
              : "Здесь появятся сохранённые проекты",
          x + 13,
          y + 118,
          w - 24,
          MUTED);
    for (int i = 0; i < visible && i + scroll < entries.size(); i++) {
      Project.Entry e = entries.get(i + scroll);
      var d = e.doc();
      int top = y + 109 + i * 25;
      if (!exchange)
        action(
            g,
            mx,
            my,
            x + 8,
            top,
            22,
            d.favorite() ? "★" : "☆",
            "Избранное",
            d.favorite(),
            () -> {
              try {
                Project.star(e);
                message = "";
                list();
              } catch (Exception ex) {
                message = "Не удалось обновить избранное";
              }
            });
      int x0 = exchange ? x + 8 : x + 34;
      B2.plate(g, x0, top, x + w - 91 - x0, 20, 2, B2.LINE, B2.header);
      item(g, d.name(), x0 + 6, top + 6, x + w - 135 - x0, INK);
      item(g, "× " + d.goals().size(), x + w - 124, top + 6, 29, TEAL);
      action(
          g,
          mx,
          my,
          x + w - 86,
          top,
          78,
          pending == e ? "Заменить?" : "Открыть",
          e.path().getFileName().toString(),
          pending == e,
          () -> open(e));
    }
    int yy = y + h - 57;
    action(g, mx, my, x + 8, yy, 23, "<", null, false, () -> scroll = max(0, scroll - visible));
    item(
        g,
        entries.isEmpty()
            ? "0"
            : (scroll + 1) + "–" + min(entries.size(), scroll + visible) + " / " + entries.size(),
        x + 37,
        yy + 6,
        75,
        MUTED);
    action(
        g,
        mx,
        my,
        x + 113,
        yy,
        23,
        ">",
        null,
        false,
        () -> scroll = min(max(0, entries.size() - visible), scroll + visible));
    action(
        g,
        mx,
        my,
        x + w - 131,
        yy,
        123,
        "Экспорт…",
        "PNG, CSV, TXT для текущего вида",
        false,
        () -> minecraft.setScreen(new ExportMenu(tree)));
    item(
        g,
        message.isEmpty()
            ? (project.active
                ? "Выбор рецептов хранится в проекте"
                : "Сохранение включит локальный выбор рецептов")
            : message,
        x + 11,
        y + h - 22,
        w - 22,
        message.isEmpty() ? MUTED : TEAL);
    if (tooltip != null) g.renderTooltip(font, Component.literal(tooltip), mx, my);
  }

  public void onClose() {
    minecraft.setScreen(tree);
  }

  public boolean mouseClicked(double mx, double my, int b) {
    for (Hit a : actions)
      if (a.contains(mx, my)) {
        if (b == 0) a.left().run();
        return true;
      }
    return super.mouseClicked(mx, my, b);
  }

  public boolean mouseScrolled(double x, double y, double h, double delta) {
    scroll = max(0, min(max(0, entries.size() - visible), scroll - (int) signum(delta)));
    return true;
  }

  public boolean keyPressed(int key, int scan, int mods) {
    if (key == 257 || key == 83 && hasControlDown()) {
      save(false, false);
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }
}
