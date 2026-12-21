package dev.craftgraph;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;

final class GraphExport {
  static Path target(String ext) throws IOException {
    Path out = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots/craftgraph");
    Files.createDirectories(out);
    return Files.createTempFile(
        out,
        "CraftGraph-"
            + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
            + "-",
        ext);
  }

  static String cell(String s) {
    if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
    return "\"" + s.replace("\"", "\"\"") + "\"";
  }

  static String csv(TreeScreen t) throws IOException {
    Path out = target(".csv");
    StringBuilder b = new StringBuilder("\ufeffРаздел;Предмет;Ключ;Количество;Единица\n");
    for (String section : List.of("Цели", "Потребность", "Сырьё", "Из инвентаря", "Остаток")) {
      var rows =
          switch (section) {
            case "Цели" -> t.p.goals;
            case "Сырьё" -> t.p.raw;
            case "Остаток" -> t.p.leftover;
            case "Из инвентаря" -> t.p.taken;
            default -> t.p.need;
          };
      rows.forEach(
          (k, v) ->
              b.append(
                      section.equals("Из инвентаря") && StockClient.mode > 0
                          ? "Из запасов"
                          : section)
                  .append(';')
                  .append(cell(t.c.name(k)))
                  .append(';')
                  .append(cell(k))
                  .append(';')
                  .append(v)
                  .append(';')
                  .append(t.c.fluids.containsKey(t.c.representative(k)) ? "мВ" : "шт.")
                  .append('\n'));
    }
    if (t.c.incomplete
        || !t.p.pending.isEmpty()
        || !t.p.locked.isEmpty()
        || !t.p.random.isEmpty()
        || !t.p.cycles.isEmpty()) b.append("Статус;Предварительный расчёт;;;\n");
    Files.writeString(out, b);
    return "CSV • screenshots/craftgraph/" + out.getFileName();
  }

  static String txt(TreeScreen t) throws IOException {
    var out = target(".txt");
    var p = t.p;
    StringBuilder text =
        new StringBuilder(
            "CraftGraph • " + (t.combined ? t.c.project.name : t.c.name(t.root)) + "\n");
    if (t.c.incomplete
        || !p.pending.isEmpty()
        || !p.locked.isEmpty()
        || !p.cycles.isEmpty()
        || !p.random.isEmpty())
      text.append("Предварительный расчёт • проверьте выбор, ограничения и шансы\n");
    java.util.function.BiConsumer<String, Map<String, Long>> section =
        (title, rows) -> {
          text.append("\n").append(title).append("\n");
          if (rows.isEmpty()) text.append("Нет\n");
          rows.forEach(
              (key, v) ->
                  text.append(t.c.name(key)).append(" × ").append(t.c.unit(key, v)).append("\n"));
        };
    section.accept("Цели", p.goals);
    section.accept("Сырьё", p.raw);
    section.accept(StockClient.mode > 0 ? "Из запасов" : "Из инвентаря", p.taken);
    text.append("\nЗапуски\n");
    p.runs.forEach(
        (id, n) -> {
          if (!p.locked.containsKey(id))
            text.append(t.c.name(t.mainKey(id))).append(" × ").append(n).append("\n");
        });
    if (!p.pending.isEmpty()) {
      text.append("\nВыберите рецепт\n");
      p.pending.forEach(k -> text.append(t.c.name(k)).append("\n"));
    }
    for (var row : Costs.total(p, t.c.costs, Profiles.data.disabledCosts))
      text.append(row.name()).append(" ").append(row.display()).append("\n");
    section.accept("Остаток", p.leftover);
    Files.writeString(out, text);
    return "TXT • screenshots/craftgraph/" + out.getFileName();
  }

  static String png(TreeScreen t, GuiGraphics g) throws IOException {
    Minecraft mc = Minecraft.getInstance();
    var win = mc.getWindow();
    int[] box = t.bounds();
    double density =
        Math.min(
            t.density,
            Math.min(16384. / Math.max(box[2], box[3]), Math.sqrt(64000000. / box[2] / box[3])));
    int w = (int) Math.ceil(box[2] * density), h = (int) Math.ceil(box[3] * density);
    int sw = win.getWidth(), sh = win.getHeight();
    var old = t.zoom;
    var hover = t.hover;
    String found = t.found;
    t.hover = null;
    t.found = null;
    t.trace();
    t.zoom = density / win.getGuiScale();
    try (NativeImage img = new NativeImage(w, h, false)) {
      for (int y = 0; y < h; y += sh)
        for (int x = 0; x < w; x += sw) {
          g.flush();
          RenderSystem.clear(256, Minecraft.ON_OSX);
          g.pose().pushPose();
          try {
            g.fill(0, 0, t.width, t.height, t.background == 2 ? 0xff080e1f : TreeScreen.DARK);
            double px = -box[0] * t.zoom - x / win.getGuiScale(),
                py = -box[1] * t.zoom - y / win.getGuiScale();
            if (t.background == 0) t.grid(g, 0, 0, t.width, t.height, px, py, t.zoom);
            g.pose().translate(px, py, 0);
            g.pose().scale((float) t.zoom, (float) t.zoom, 1);
            t.exportCanvas(g);
            g.flush();
          } finally {
            g.pose().popPose();
          }
          try (var tile = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            tile.copyRect(img, 0, 0, x, y, Math.min(sw, w - x), Math.min(sh, h - y), false, false);
          }
          t.hits.clear();
        }
      if (t.background == 2) {
        for (int y = 0; y < h; y++)
          for (int x = 0; x < w; x++) {
            if ((img.getPixelRGBA(x, y) & 0xffffff) == 0x1f0e08) img.setPixelRGBA(x, y, 0);
          }
      }
      Path out = target(".png");
      img.writeToFile(out);
      return "PNG " + w + "×" + h + " • screenshots/craftgraph";
    } finally {
      t.zoom = old;
      t.hover = hover;
      t.found = found;
      t.hits.clear();
      t.trace();
      RenderSystem.clear(256, Minecraft.ON_OSX);
    }
  }
}
