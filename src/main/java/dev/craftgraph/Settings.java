package dev.craftgraph;

import static dev.craftgraph.Options.*;
import static dev.craftgraph.TreeScreen.*;
import static java.lang.Math.*;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class Settings extends Screen {
  final TreeScreen parent;
  final Map<String, Integer> draft = new TreeMap<>(Profiles.data.options);
  final Set<String> stars = new TreeSet<>(Profiles.data.stars);
  final Map<String, Map<String, Integer>> profiles = new TreeMap<>(Profiles.data.presets);
  final List<Click> actions = new ArrayList<>();
  final Path dir = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("craftgraph/styles");

  record Click(int x, int y, int w, int h, Runnable act, String hint) {
    boolean hit(double a, double b) {
      return a >= x && a < x + w && b >= y && b < y + h;
    }
  }

  int group = 2, scroll, nav, limit, l, r, top, bottom, split;
  EditBox search, name;
  String note = "", chosen = "";

  Settings(TreeScreen parent) {
    super(Component.literal("Настройки CraftGraph"));
    this.parent = parent;
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void onClose() {
    minecraft.setScreen(parent);
  }

  protected void init() {
    l = max(3, (width - 700) / 2);
    r = width - l;
    top = max(3, (height - 395) / 2);
    bottom = height - top;
    split = l + min(185, (r - l) / 3);
    int sw = min(173, (r - l) / 3);
    search = new EditBox(font, r - sw - 27, top + 7, sw, 17, Component.literal("Поиск"));
    search.setHint(Component.literal("Поиск настроек"));
    search.setResponder(
        v -> {
          scroll = 0;
          note = "";
        });
    addWidget(search);
    name =
        new EditBox(
            font, split + 10, top + 48, r - split - 20, 18, Component.literal("Имя профиля"));
    name.setHint(Component.literal("Имя профиля"));
    name.setMaxLength(40);
    addWidget(name);
  }

  void line(GuiGraphics g, String label, int x, int y, int w, int color) {
    Mini.text(g, label, x, y, w, color);
  }

  private static final int[] sectionIcons = {13, 15, 24, 21, 7, 16, 19, 0, 12, 6, 17, 14, 32};

  void button(GuiGraphics g, String label, int x, int y, int w, boolean active, Runnable act) {
    B2.title(g, x, y, w, 18, active);
    int section = Arrays.asList(sections).indexOf(label);
    if (section >= 0) B2.icon(g, sectionIcons[section], x + 4, y + 2, active ? TEAL : INK);
    if (label.equals("☆") || label.equals("★")) B2.icon(g, 17, x + 2, y + 2, active ? GOLD : MUTED);
    else line(g, label, x + (section >= 0 ? 21 : 5), y + 5, w - (section >= 0 ? 25 : 9), INK);
    actions.add(new Click(x, y, w, 18, act, label));
  }

  void group(int i) {
    group = i;
    scroll = 0;
    search.setValue("");
    note = "";
  }

  void apply() {
    var d = Profiles.data;
    d.options = new TreeMap<>(draft);
    B2.refresh();
    if (!Options.on("restorePins")) d.savedPins.remove(Profiles.world());
    d.stars = new TreeSet<>(stars);
    d.presets = new TreeMap<>(profiles);
    Profiles.save();
    Mini.clear();
    Tracker.update(true);
    onClose();
  }

  void adjust(Opt o, int step) {
    int value = val(draft, o.key()) + step * o.step();
    if (o.labels().length != 0) value = Math.floorMod(value, o.max() + 1);
    draft.put(o.key(), Math.clamp(value, o.min(), o.max()));
    if (o.key().equals("perf")) Options.preset(draft, value);
    if (o.key().equals("theme")) Palette71.apply(draft, value);
  }

  int contrast(int rgb) {
    return ((rgb >> 16) * 299 + ((rgb >> 8) & 255) * 587 + (rgb & 255) * 114) > 140000
        ? 0xff111111
        : 0xffffffff;
  }

  int color(String key) {
    return 0xff000000 | val(draft, key);
  }

  static int lines74(String k) {
    return switch (k) {
      case "travel" -> 4;
      case "liquidStyle" -> 2;
      case "mode" -> 3;
      default -> 1;
    };
  }

  void preview(GuiGraphics g, int x, int y, int w, int mode) {
    int a = x + w - 103, b = x + w - 26;
    g.renderItem(
        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG), a, y);
    g.renderItem(
        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS), b, y);
    Options.tick(g, a + 10, y + 11, val(draft, "check") / 100f, color("ready"));
    int v = val(draft, "line"), n = max(v + 2, val(draft, "wire"));
    g.fill(
        a + 18, y + 8 - n / 2, b - 3, y + 8 - n / 2 + n, mode == 1 ? color("ready") : 0xffedb450);
    if (mode == 2) g.fill(a + 18, y + 8 - v / 2, b - 3, y + 8 - v / 2 + v, color("ready"));
  }

  void profile(String op) {
    try {
      String text = name.getValue().strip();
      if (!text.matches("[a-zA-Zа-яА-ЯёЁ0-9 _-]{1,40}")) throw new IllegalArgumentException();
      var file = dir.resolve(text + ".json");
      switch (op) {
        case "Записать" -> profiles.put(text, new TreeMap<>(draft));
        case "Копировать", "Переименовать" -> {
          if (!profiles.containsKey(chosen) || profiles.containsKey(text))
            throw new IllegalArgumentException();
          profiles.put(text, new TreeMap<>(profiles.get(chosen)));
          if (op.equals("Переименовать")) profiles.remove(chosen);
        }
        case "Экспорт JSON" -> {
          Files.createDirectories(dir);
          var map = new TreeMap<>(draft);
          map.putIfAbsent("mode", val(draft, "mode"));
          Files.writeString(file, Project.JSON.toJson(map), StandardOpenOption.CREATE_NEW);
        }
        case "Импорт JSON" -> {
          if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 65536)
            throw new IllegalArgumentException();
          var obj = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
          Map<String, Integer> values = new TreeMap<>();
          for (var e : obj.entrySet()) {
            String k = e.getKey();
            var v = e.getValue();
            if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber())
              throw new IllegalArgumentException();
            int n = v.getAsBigDecimal().intValueExact();
            if (k.equals(Palette71.VERSION)) {
              if (n != 1) throw new IllegalArgumentException();
              values.put(k, n);
              continue;
            }
            var o = schema.get(k);
            if (o == null) {
              if (!Set.of("anchorX", "anchorY", "panX", "panY", "magnify").contains(k)
                  || Math.abs((long) n) > 100000) throw new IllegalArgumentException();
            } else if (n < o.min() || n > o.max()) throw new IllegalArgumentException();
            values.put(k, n);
          }
          if (values.isEmpty()) throw new IllegalArgumentException();
          draft.clear();
          Palette71.upgrade(values);
          draft.putAll(values);
        }
      }
      chosen = text;
      note = op + " • " + text;
    } catch (Exception ex) {
      note = "Проверьте имя и JSON • исходные данные сохранены";
    }
  }

  void drawProfiles(GuiGraphics g, int mx, int my, float dt) {
    int x = split + 10, y = top + 72, w = (r - x - 14) / 2;
    name.render(g, mx, my, dt);
    int i = 0;
    for (String op :
        List.of("Записать", "Копировать", "Переименовать", "Экспорт JSON", "Импорт JSON")) {
      button(g, op, x + (i % 2) * (w + 3), y + (i / 2) * 20, w, false, () -> profile(op));
      i++;
    }
    y += 65;
    line(g, "config/craftgraph/styles", x, y, w * 2, TEAL);
    y += 14;
    limit = max(0, profiles.size() - max(1, (bottom - y - 35) / 20));
    for (String k : profiles.keySet().stream().skip(scroll).toList()) {
      if (y + 18 >= bottom - 30) break;
      button(
          g,
          k,
          x,
          y,
          w * 2,
          chosen.equals(k),
          () -> {
            chosen = k;
            name.setValue(k);
            draft.clear();
            draft.putAll(profiles.get(k));
          });
      y += 20;
    }
  }

  public void render(GuiGraphics g, int mx, int my, float dt) {
    Options.previewColors = draft;
    try {
      B2.refresh();
      renderPreview(g, mx, my, dt);
    } finally {
      Options.previewColors = null;
      B2.refresh();
    }
  }

  void renderPreview(GuiGraphics g, int mx, int my, float dt) {
    actions.clear();
    g.fill(0, 0, width, height, 0xef000000 | (DARK & 0xffffff));
    B2.plate(g, l, top, r - l, bottom - top, 5, B2.LINE, DARK);
    B2.icon(g, 13, l + 8, top + 8, TEAL);
    line(g, "Настройки CraftGraph", l + 27, top + 10, search.getX() - l - 30, INK);
    search.render(g, mx, my, dt);
    button(g, "×", r - 22, top + 6, 17, false, this::onClose);
    int rows = (bottom - top - 65) / 20;
    nav = Math.clamp(nav, 0, max(0, sections.length - rows));
    for (int i = nav; i < min(nav + rows, sections.length); i++) {
      int idx = i;
      button(
          g,
          sections[i],
          l + 6,
          top + 32 + (i - nav) * 20,
          split - l - 10,
          group == i,
          () -> group(idx));
    }
    int x = split + 5, w = r - x - 7, y = top + 31;
    String filter = search.getValue().strip().toLowerCase(Locale.ROOT);
    name.visible = group == 9 && filter.isBlank();
    if (name.visible) drawProfiles(g, mx, my, dt);
    else {
      var list = new ArrayList<Opt>();
      String last = "";
      for (var o : schema.values()) {
        if (filter.isBlank()
            ? (group == 10 ? !stars.contains(o.key()) : o.group() != group)
            : !(o.label() + " " + o.sub() + " " + sections[o.group()])
                .toLowerCase(Locale.ROOT)
                .contains(filter)) continue;
        list.add(o);
      }
      int capacity = (bottom - y - 36) / 21;
      int index = 0;
      int lines = 0;
      for (var o : list) {
        if (!o.sub().equals(last)) {
          last = o.sub();
          lines++;
        }
        lines += lines74(o.key());
      }
      if (group == 4 || group == 7 || group == 3 || group == 6) lines++;
      limit = max(0, lines - capacity);
      scroll = min(scroll, limit);
      last = "";
      if (list.isEmpty()) line(g, "Нет настроек", x + 8, y + 6, w - 16, MUTED);
      for (var o : list) {
        String k = o.key();
        int value = val(draft, k);
        if (!o.sub().equals(last)) {
          last = o.sub();
          int yy = y + 21 * (index++ - scroll);
          if (yy >= y && yy + 19 < bottom - 30) {
            B2.title(g, x, yy, w, 19, true);
            line(
                g,
                last.equals("Готовность") ? "Готовность ресурсов" : last,
                x + 7,
                yy + 5,
                w - 12,
                INK);
          }
        }
        for (int j = 0; j < (lines74(k)); j++) {
          int yy = y + 21 * (index++ - scroll);
          if (yy < y || yy + 19 >= bottom - 30) continue;
          int v = j;
          B2.plate(g, x, yy, w, 20, 2, EDGE, PAPER);
          if (lines74(k) > 1) {
            button(
                g,
                (value == j ? "● " : "○ ") + o.display(j),
                x + 19,
                yy + 1,
                w > 315 ? w - 135 : !k.equals("mode") && w > 184 ? w - 118 : w - 22,
                value == j,
                () -> draft.put(k, v));
            if (k.equals("mode")) {
              if (w > 315) preview(g, x, yy + 2, w, j);
            } else if (w > 184)
              new Wires72(parent, parent.root)
                  .preview(g, x + w - 94, yy + 10, 80, k.equals("travel") ? j : 4 + j);
          } else {
            boolean rgb = o.max() == 0xffffff;
            int box =
                o.labels().length > 0 && o.max() == 1
                    ? 48
                    : rgb ? 70 : k.equals("perf") ? 135 : o.labels().length > 2 ? 99 : 52;
            int pos = x + w - box - 23;
            line(g, o.label(), x + 22, yy + 6, pos - x - 43, value != o.initial() ? GOLD : INK);
            button(g, "−", pos - 18, yy + 1, 17, false, () -> adjust(o, -1));
            if (rgb) g.fill(pos, yy + 2, pos + box, yy + 18, color(k));
            String txt = rgb ? String.format("#%06X", value) : o.display(value);
            line(g, txt, pos + 4, yy + 6, box - 2, rgb ? contrast(value) : value == 1 ? TEAL : INK);
            actions.add(
                new Click(
                    pos,
                    yy,
                    box,
                    19,
                    () -> {
                      if (rgb) minecraft.setScreen(new ColorEdit(this, o));
                      else adjust(o, 1);
                    },
                    o.label()));
            button(g, "+", pos + box + 1, yy + 1, 18, false, () -> adjust(o, 1));
          }
          button(
              g,
              stars.contains(k) ? "★" : "☆",
              x + 1,
              yy + 1,
              17,
              stars.contains(k),
              () -> {
                if (!stars.remove(k)) stars.add(k);
              });
          actions.add(
              new Click(
                  x + 20,
                  yy,
                  w - 20,
                  19,
                  () -> {
                    if (k.equals("perf")) Options.preset(draft, 1);
                    else if (k.equals("theme")) Palette71.apply(draft, 0);
                    else draft.remove(k);
                  },
                  o.label() + " • ПКМ для сброса"));
        }
      }
      int yy = y + 21 * (index - scroll);
      if (yy >= y && yy + 19 < bottom - 30 && filter.isBlank()) {
        if (group == 6)
          button(
              g,
              "Сбросить отметки проекта…",
              x,
              yy,
              w,
              false,
              () ->
                  minecraft.setScreen(
                      new net.minecraft.client.gui.screens.ConfirmScreen(
                          ok -> {
                            if (ok) {
                              Profiles.data.progress.remove(Orders.key(parent));
                              Profiles.save();
                              Tracker.update(true);
                            }
                            minecraft.setScreen(this);
                          },
                          Component.literal("Убрать все отметки?"),
                          Component.literal(
                              "Только этот проект в текущем мире. Предметы не меняются."))));
        if (group == 4)
          button(
              g,
              "Склад и МЭ-сеть",
              x,
              yy,
              w,
              false,
              () -> minecraft.setScreen(new StockMenu(parent)));
        if (group == 3)
          button(
              g,
              "Редактор HUD",
              x,
              yy,
              w,
              false,
              () -> {
                if (val(draft, "modern") != 0) Profiles.data.hud = true;
                else if (Tracker.pins.isEmpty()) Tracker.pin(parent);
                apply();
                if (Mini.active()) minecraft.setScreen(new Mini(parent));
              });
        if (group == 7)
          button(
              g,
              "Назначение клавиш",
              x,
              yy,
              w,
              false,
              () ->
                  minecraft.setScreen(
                      new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(
                          this, minecraft.options)));
      }
    }
    if (limit > 0) {
      int pos = top + 32 + scroll * (bottom - top - 79) / limit;
      g.fill(r - 5, pos, r - 3, pos + 14, TEAL);
    }
    int bw = (r - l - 19) / 4;
    button(g, "По умолчанию", l + 5, bottom - 24, bw, false, draft::clear);
    button(
        g,
        "Сброс раздела",
        l + 8 + bw,
        bottom - 24,
        bw,
        false,
        () ->
            draft.keySet().removeIf(k -> schema.containsKey(k) && schema.get(k).group() == group));
    button(g, "Отмена", l + 11 + bw * 2, bottom - 24, bw, false, this::onClose);
    button(g, "Применить", l + 14 + bw * 3, bottom - 24, bw, true, this::apply);
    if (!note.isBlank()) line(g, note, x + 2, top + 33, w - 5, GOLD);
    for (var a : actions)
      if (a.hit(mx, my) && a.hint.contains("ПКМ")) {
        g.renderTooltip(font, Component.literal(a.hint), mx, my);
        break;
      }
  }

  public boolean mouseScrolled(double x, double y, double h, double v) {
    if (x < split) nav -= (int) signum(v);
    else scroll = Math.clamp(scroll - (int) signum(v), 0, limit);
    return true;
  }

  public boolean mouseClicked(double x, double y, int b) {
    for (var a : actions)
      if (a.hit(x, y) && (b == 1) == a.hint.contains("ПКМ")) {
        a.act.run();
        return true;
      }
    return super.mouseClicked(x, y, b);
  }

  static final class ColorEdit extends Screen {
    final Settings owner;
    final Opt opt;
    EditBox field;

    ColorEdit(Settings owner, Opt opt) {
      super(Component.literal(opt.label()));
      this.owner = owner;
      this.opt = opt;
    }

    protected void init() {
      field = new EditBox(font, width / 2 - 62, height / 2 - 10, 124, 20, title);
      field.setMaxLength(6);
      field.setValue(String.format("%06X", val(owner.draft, opt.key())));
      addWidget(field);
      setFocused(field);
      field.setHighlightPos(0);
    }

    public void render(GuiGraphics g, int x, int y, float dt) {
      g.fill(0, 0, width, height, DARK);
      g.drawCenteredString(font, title, width / 2, height / 2 - 32, INK);
      field.render(g, x, y, dt);
      g.drawCenteredString(font, "RRGGBB • Enter", width / 2, height / 2 + 22, TEAL);
      if (field.getValue().matches("[0-9a-fA-F]{6}"))
        g.fill(
            width / 2 + 68,
            height / 2 - 9,
            width / 2 + 86,
            height / 2 + 9,
            0xff000000 | Integer.parseInt(field.getValue(), 16));
    }

    public void onClose() {
      minecraft.setScreen(owner);
    }

    public boolean keyPressed(int k, int s, int m) {
      if (k == 257 && field.getValue().matches("[0-9a-fA-F]{6}")) {
        owner.draft.put(opt.key(), Integer.parseInt(field.getValue(), 16));
        onClose();
        return true;
      }
      return super.keyPressed(k, s, m);
    }
  }
}
