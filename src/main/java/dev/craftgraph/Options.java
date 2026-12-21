package dev.craftgraph;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;

final class Options {
  static final String[] sections = {
    "Общие",
    "Дерево крафта",
    "Внешний вид",
    "Игровой HUD",
    "Ресурсы и хранилища",
    "Рецепты и механизмы",
    "Проекты и прогресс",
    "Управление",
    "Производительность",
    "Профили настроек",
    "Избранное",
    "Выбор рецепта",
    "Движение ресурсов"
  };
  static final Map<String, Opt> schema = new LinkedHashMap<>();

  record Opt(
      String key,
      int group,
      String sub,
      String label,
      int initial,
      int min,
      int max,
      int step,
      String... labels) {
    String display(int v) {
      return labels.length == 0 ? "" + v : labels[v];
    }
  }

  static void add(
      String k,
      int g,
      String sub,
      String title,
      int initial,
      int lo,
      int hi,
      int step,
      String... labels) {
    schema.put(k, new Opt(k, g, sub, title, initial, lo, hi, step, labels));
  }

  static void flag(String k, int g, String sub, String label, boolean def) {
    add(k, g, sub, label, def ? 1 : 0, 0, 1, 1, "Выкл", "Вкл");
  }

  static void color(String k, int g, String name, int v) {
    add(k, g, "Цвета", name, v, 0, 0xffffff, 1);
  }

  static {
    add(
        "theme",
        2,
        "Оформление",
        "Общая тема",
        0,
        0,
        Palette71.ALL.size() - 1,
        1,
        Palette71.ALL.stream().map(Palette71::title).toArray(String[]::new));
    flag("motion", 0, "Интерфейс", "Анимации кнопок и ветвей", true);
    flag("shine", 0, "Интерфейс", "Блик готовности", true);
    flag("arrows", 5, "Механизмы", "Движение стрелок", true);
    flag("resumeTree", 6, "Сеанс", "Сохранять дерево и вкладки при выходе", true);
    flag("restorePins", 6, "Цели HUD", "Восстанавливать цели HUD при входе", true);
    add("pickerWidth", 11, "Размеры", "Ширина окна, %", 48, 34, 72, 1);
    add("pickerRows", 11, "Размеры", "Карточек на странице", 4, 1, 4, 1);
    add("pickerScale", 11, "Размеры", "Масштаб схемы, %", 155, 80, 240, 5);
    add("veil", 11, "Оформление", "Затемнение фона, %", 82, 20, 100, 5);
    flag("pickerTip", 11, "Оформление", "Подсказки ингредиентов", true);
    flag("rememberTab", 11, "Выбор", "Помнить станцию и страницу", true);
    flag("starsFirst", 11, "Выбор", "Избранные рецепты сверху", true);
    flag("tips", 0, "Интерфейс", "Подсказки в дереве", true);
    add("speed", 0, "Интерфейс", "Скорость анимации, %", 100, 0, 200, 25);
    flag("autoSave", 0, "Интерфейс", "Запоминать положение HUD", true);
    add("mesh", 1, "Полотно", "Яркость сетки, %", 15, 0, 65, 5);
    flag("miniMotion", 3, "Мини-дерево", "Анимация выбора", true);
    flag("ingredients", 11, "Оформление", "Подписывать сырьё", true);
    add("gap", 1, "Полотно", "Расстояние по горизонтали", 48, 32, 144, 8);
    add("orderGap", 1, "Полотно", "Между деревьями проекта", 58, 34, 186, 8);
    add("space", 1, "Полотно", "Расстояние по вертикали", 18, 12, 60, 3);
    flag("expand", 1, "Полотно", "Раскрыть при первом открытии", false);
    add("zoom", 1, "Полотно", "Начальный масштаб, %", 0, 0, 200, 10);
    flag("names", 1, "Карточки", "Названия рецептов", true);
    flag("counts", 1, "Карточки", "Количество в слотах", true);
    add(
        "mode",
        2,
        "Готовность",
        "Индикация",
        2,
        0,
        2,
        1,
        "Только галочка",
        "Зелёный путь",
        "Комбинированный");
    add("check", 2, "Готовность", "Размер галочки, %", 100, 60, 160, 10);
    add("line", 2, "Готовность", "Толщина полоски", 1, 1, 4, 1);
    flag("partial", 2, "Готовность", "Частичное выполнение", true);
    add("wire", 2, "Линии", "Толщина связи", 3, 1, 7, 1);
    add(
        "travel",
        12,
        "Предметы",
        "Движение",
        0,
        0,
        3,
        1,
        "Выключено",
        "Предметы",
        "Частицы",
        "Со следом");
    add(
        "liquidStyle",
        12,
        "Жидкости при включённом движении",
        "Жидкость",
        0,
        0,
        1,
        1,
        "Поток",
        "Капли");
    add("velocity", 12, "Движение", "Скорость предметов", 42, 10, 160, 2);
    add("liquidSpeed", 12, "Движение", "Скорость жидкости", 56, 10, 160, 2);
    add("parcel", 12, "Движение", "Размер значков", 10, 4, 16, 1);
    add("density", 12, "Движение", "Плотность, %", 100, 25, 200, 5);
    add("aura", 12, "Движение", "Свечение, %", 55, 0, 100, 5);
    add("trail", 12, "Движение", "Длина следа", 12, 0, 32, 1);
    add("parcelLimit", 8, "Отрисовка", "Лимит движущихся объектов", 100, 10, 400, 10);
    flag("original", 2, "Линии", "Цвет предмета", true);
    add("alpha", 2, "Линии", "Непрозрачность, %", 100, 30, 100, 5);
    color("back", 2, "Фон", 0x080f20);
    color("card", 2, "Карточки", 0x19233b);
    color("edge", 2, "Обводки", 0x7c98bd);
    color("text", 2, "Текст", 0xecf1f7);
    color("accent", 2, "Акцент", 0x64eafb);
    color("muted", 2, "Подписи", 0xb4c6df);
    color("header", 2, "Заголовки", 0x273b57);
    color("active", 2, "Активная кнопка", 0x075976);
    color("gold", 2, "Выделение", 0xffcb70);
    color("up", 2, "Входящие пути", 0xff5959);
    color("down", 2, "Потребители", 0x62e995);
    color("ready", 2, "Готовность", 0x50ef80);
    color("base", 2, "Цвет связи", 0x79accf);
    flag("modern", 3, "Общие", "Интерактивный HUD", true);
    flag("auto", 3, "Общие", "Этапы при открытии контейнера", false);
    add("opacity", 3, "Общие", "Непрозрачность фона, %", 89, 20, 100, 5);
    add("scale", 3, "Общие", "Размер текста и иконок, %", 100, 65, 150, 5);
    for (int i = 0; i < 2; i++) {
      String sub = i == 0 ? "Мини-дерево" : "Этапы крафта";
      add("w" + i, 3, sub, "Ширина, %", 20, 12, 75, 1);
      add("h" + i, 3, sub, "Высота, %", i == 0 ? 21 : 19, 10, 65, 1);
      flag("fold" + i, 3, sub, "Свернуть панель", false);
    }
    flag("info", 3, "Мини-дерево", "Подсказки в режиме управления", true);
    add("detailZoom", 3, "Мини-дерево", "Порог показа рецепта, %", 150, 110, 400, 10);
    flag("inventoryButton", 5, "JEI и EMI", "Дерево рядом с поиском", true);
    flag("previewCost", 11, "Рецепты", "Сырьё и дефицит при наведении", true);
    flag("detail", 3, "Мини-дерево", "Рецепты при приближении", true);
    flag("wires", 3, "Мини-дерево", "Показывать связи", true);
    add("rows", 3, "Этапы крафта", "Строк на странице", 6, 1, 24, 1);
    flag("sort", 3, "Этапы крафта", "Сначала недостающие", true);
    flag("slots", 4, "Контейнеры", "Подсвечивать фон слотов", true);
    color("slot", 4, "Фон нужного слота", 0x3eeaf2);
    add("slotAlpha", 4, "Контейнеры", "Непрозрачность, %", 48, 10, 90, 5);
    flag("fluids", 4, "Список HUD", "Жидкости", true);
    flag("tools", 4, "Список HUD", "Катализаторы", true);
    flag("create", 5, "Механизмы", "Анимации Create", true);
    flag("machines", 5, "Карточки", "Значок станции", true);
    flag("chances", 5, "Карточки", "Шанс в сетке", true);
    flag("cost", 5, "Сводка", "Особые затраты", true);
    flag("hide", 6, "Выполнение", "Скрыть готовые ветви", false);
    flag("hideRows", 6, "Выполнение", "Скрыть готовые строки", false);
    flag("menu", 7, "Взаимодействие", "Действия по ПКМ в дереве", true);
    flag("hold", 7, "Взаимодействие", "Удерживать клавишу HUD", false);
    add("wheel", 7, "Взаимодействие", "Шаг колеса, %", 14, 4, 35, 1);
    add(
        "direction",
        1,
        "Полотно",
        "Направление дерева",
        0,
        0,
        3,
        1,
        "Слева направо",
        "Справа налево",
        "Сверху вниз",
        "Снизу вверх");
    add("snap", 1, "Полотно", "Шаг привязки к сетке", 8, 4, 32, 4);
    add("curve", 2, "Связи", "Форма линий", 0, 0, 2, 1, "Прямые углы", "Скругления", "Кривые");
    add("perf", 8, "Профиль", "Режим", 1, 0, 2, 1, "Качество", "Баланс", "Производительность");
    add("lod", 8, "Отрисовка", "Иконки при масштабе ниже, %", 40, 10, 75, 5);
    add("detailSteps", 8, "Отрисовка", "Точность кривых", 10, 4, 20, 2);
    add("limit", 8, "Отрисовка", "Предел детализации HUD", 100, 10, 500, 10);
    add("transitionLimit", 8, "Отрисовка", "Лимит карточек в переходе", 1200, 100, 10000, 100);
    add("slide", 8, "Отрисовка", "Переходы ветвей, мс", 260, 0, 500, 20);
    flag("animate", 8, "Отрисовка", "Анимации механизмов", true);
    add("tick", 8, "Обновление", "Проверка инвентаря, тики", 5, 1, 40, 1);
    add("refresh", 8, "Обновление", "Полный пересчёт, тики", 60, 20, 200, 10);
    add("cache72", 8, "Память", "Ветвей в кэше подсказок", 24, 0, 100, 4);
  }

  static void preset(Map<String, Integer> map, int n) {
    String[] keys = {
      "animate",
      "motion",
      "miniMotion",
      "shine",
      "tick",
      "refresh",
      "limit",
      "lod",
      "detailSteps",
      "cache72",
      "slide",
      "create",
      "arrows",
      "speed"
    };
    int[][] values = {
      {1, 1, 1, 1, 3, 40, 200, 25, 18, 48, 320, 1, 1, 100},
      {1, 1, 1, 1, 5, 60, 100, 40, 10, 24, 260, 1, 1, 100},
      {0, 0, 0, 0, 10, 100, 40, 55, 4, 8, 0, 0, 0, 100}
    };
    for (int i = 0; i < keys.length; i++) map.put(keys[i], values[n][i]);
    map.put("transitionLimit", n == 0 ? 4000 : n == 1 ? 1200 : 200);
    map.put("parcelLimit", n == 0 ? 240 : n == 1 ? 100 : 30);
    map.put("perf", n);
  }

  static int val(Map<String, Integer> data, String key) {
    var o = schema.get(key);
    return Math.clamp(data.getOrDefault(key, o.initial), o.min, o.max);
  }

  static Map<String, Integer> previewColors;

  static int get(String k) {
    if (previewColors != null) return val(previewColors, k);
    return val(Profiles.data.options, k);
  }

  static int rgb(String k) {
    return 0xff000000 | get(k);
  }

  static boolean on(String k) {
    return get(k) > 0;
  }

  static long time() {
    return on("animate") ? clock() : 0;
  }

  static long clock() {
    return net.minecraft.Util.getMillis() * get("speed") / 100;
  }

  static void tick(GuiGraphics g, int x, int y, float scale, int color) {
    g.pose().pushPose();
    g.pose().translate(x, y, 235);
    g.pose().scale(scale, scale, 1);
    for (int i = 0; i < 9; i++) {
      int v = i < 3 ? i : 6 - i;
      g.fill(i, v, i + 2, v + 2, 0xff071321);
      g.fill(i, v - 1, i + 2, v + 1, color);
    }
    if (on("shine") && time() > 0) {
      int p = (int) (time() / 45 % 55);
      if (p < 9) {
        int y0 = p < 3 ? p : 6 - p;
        g.fill(p, y0 - 1, p + 2, y0 + 1, 0xffffffff);
      }
    }
    g.pose().popPose();
  }

  static void path(GuiGraphics g, int x, int y, int u, int v, int col, boolean ready) {
    int style = get("mode"), stripe = get("line");
    int width = Math.max(get("wire"), ready && style == 2 ? stripe + 2 : 1);
    int a = Math.min(x, u), b = Math.min(y, v), c = Math.max(x, u), d = Math.max(y, v);
    int tint = ready && style == 1 ? rgb("ready") : col;
    for (int pass = 0; pass < 2; pass++) {
      int n = width / 2;
      g.fill(
          a - n,
          b - n,
          c + width - n,
          d + width - n,
          (get("alpha") * 255 / 100 << 24) | (tint & 0xffffff));
      if (!ready || style != 2) break;
      width = stripe;
      tint = rgb("ready");
    }
  }
}
