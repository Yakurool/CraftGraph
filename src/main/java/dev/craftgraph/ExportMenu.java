package dev.craftgraph;

import static dev.craftgraph.TreeScreen.*;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class ExportMenu extends Screen {
  final TreeScreen t;
  final List<Hit> actions = new ArrayList<>();

  ExportMenu(TreeScreen tree) {
    super(Component.literal("Экспорт"));
    t = tree;
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void onClose() {
    minecraft.setScreen(t);
  }

  void button(GuiGraphics g, int left, int top, int w, String text, boolean active, Runnable fn) {
    B2.title(g, left, top, w, 21, active);
    g.drawString(font, text, left + (w - font.width(text)) / 2, top + 6, INK);
    actions.add(new Hit(left, top, w, 21, null, null, fn, null));
  }

  public void render(GuiGraphics g, int mx, int my, float dt) {
    actions.clear();
    g.fill(0, 0, width, height, DARK);
    t.grid(g, 0, 0, width, height, 0, 0, 1.3);
    int w = Math.min(360, width - 10), x = (width - w) / 2, y = (height - 188) / 2;
    B2.plate(g, x, y, w, 188, 5, B2.LINE, PAPER);
    g.drawString(font, t.combined ? "Экспорт проекта" : "Экспорт вкладки", x + 12, y + 11, TEAL);
    button(g, x + w - 32, y + 5, 23, "×", false, this::onClose);
    button(
        g,
        x + 10,
        y + 34,
        w - 20,
        t.fullImage ? "PNG • все доступные ветви" : "PNG • как на полотне",
        t.fullImage,
        () -> t.fullImage = !t.fullImage);
    String[] names = {"Сетка", "Однотонный", "Прозрачный"};
    button(
        g,
        x + 10,
        y + 60,
        w - 20,
        "Фон • " + names[t.background],
        false,
        () -> t.background = (t.background + 1) % 3);
    int size = (w - 26) / 3;
    for (int i = 0; i < 3; i++) {
      int n = 2 << i;
      button(
          g, x + 10 + i * (size + 3), y + 86, size, "×" + n, t.density == n, () -> t.density = n);
    }
    g.drawString(font, "До 16 384 пикс. по стороне и 64 Мп", x + 11, y + 116, MUTED);
    button(
        g,
        x + 10,
        y + 133,
        size,
        "PNG",
        true,
        () -> {
          onClose();
          t.exportImage();
        });
    button(
        g,
        x + 13 + size,
        y + 133,
        size,
        "CSV",
        false,
        () -> {
          onClose();
          t.exportTable();
        });
    button(
        g,
        x + 16 + 2 * size,
        y + 133,
        size,
        "TXT",
        false,
        () -> {
          onClose();
          try {
            t.notice = GraphExport.txt(t);
          } catch (Exception ex) {
            t.notice = "Ошибка записи TXT";
          }
        });
    g.drawString(font, "screenshots/craftgraph", x + 11, y + 166, MUTED);
  }

  public boolean mouseClicked(double x, double y, int b) {
    for (Hit a : actions)
      if (a.contains(x, y)) {
        if (b == 0) a.left().run();
        return true;
      }
    return false;
  }
}
