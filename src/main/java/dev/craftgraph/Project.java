package dev.craftgraph;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.fluids.FluidStack;

final class Project {
  static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
  static final int LIMIT = 4 * 1024 * 1024;

  record Goal(JsonElement item, JsonElement fluid, int count, Layout layout) {}

  record Layout(
      Set<String> open,
      Map<String, int[]> offsets,
      Set<Integer> folded,
      Map<String, Layout72.Point> pins,
      Edit72.Camera camera,
      Integer direction) {
    static Layout of(TreeScreen t) {
      return t == null
          ? new Layout(Set.of(), Map.of(), Set.of(), Map.of(), null, null)
          : new Layout(
              Set.copyOf(t.expanded),
              Map.copyOf(t.offsets),
              Set.copyOf(t.folded),
              Map.copyOf(t.edit.pins),
              t.firstShow && !t.edit.restored ? null : t.edit.camera(),
              t.edit.dir);
    }

    void apply(TreeScreen t) {
      if (open == null
          || offsets == null
          || folded == null
          || open.contains(null)
          || offsets.size() > 10000) throw new IllegalArgumentException();
      if (pins != null) {
        if (pins.size() > 10000) throw new IllegalArgumentException();
        pins.forEach(
            (k, v) -> {
              if (v == null || Math.abs((long) v.x()) > 1000000 || Math.abs((long) v.y()) > 1000000)
                throw new IllegalArgumentException();
              t.edit.pins.put(k, v);
            });
      }
      t.edit.camera(camera);
      if (direction != null) t.edit.dir = direction;
      t.expanded.addAll(open);
      t.folded.addAll(folded);
      offsets.forEach(
          (k, v) -> {
            if (k == null
                || v == null
                || v.length != 2
                || Math.abs((long) v[0]) > 1000000
                || Math.abs((long) v[1]) > 1000000) throw new IllegalArgumentException();
            t.offsets.put(k, v);
          });
    }
  }

  record Doc(
      int version,
      String name,
      boolean favorite,
      List<Goal> goals,
      Map<String, String> overrides,
      Layout overview) {}

  record Entry(Path path, Doc doc) {}

  static Path directory(boolean exchange) {
    return exchange
        ? Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots/craftgraph/projects")
        : FMLPaths.CONFIGDIR.get().resolve("craftgraph/projects");
  }

  static Doc read(Path path) throws IOException {
    if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > LIMIT)
      throw new IOException();
    var doc = JSON.fromJson(Files.readString(path), Doc.class);
    if (doc == null
        || doc.version != 1
        || doc.goals == null
        || doc.goals.isEmpty()
        || doc.goals.size() > 24
        || doc.name == null
        || doc.name.isBlank()
        || doc.name.length() > 48
        || doc.name.chars().anyMatch(Character::isISOControl)
        || doc.overrides == null
        || doc.overrides.size() > 20000
        || doc.overview == null) throw new IOException();
    for (var g : doc.goals)
      if (g == null
          || g.count < 1
          || g.count > 9999999
          || (g.item == null) == (g.fluid == null)
          || g.layout == null) throw new IOException();
    if (doc.overrides.containsValue(null)
        || doc.overrides.keySet().stream().anyMatch(String::isBlank)) throw new IOException();
    return doc;
  }

  static void write(Path path, Doc doc) throws IOException {
    Files.createDirectories(path.getParent());
    Path tmp = Files.createTempFile(path.getParent(), "cg-", ".part");
    try {
      Files.writeString(tmp, JSON.toJson(doc));
      read(tmp);
      try {
        Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException ex) {
        Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
      }
    } finally {
      Files.deleteIfExists(tmp);
    }
  }

  static void star(Entry e) throws IOException {
    var doc = read(e.path);
    write(e.path, new Doc(1, doc.name, !doc.favorite, doc.goals, doc.overrides, doc.overview));
  }

  TreeScreen board;
  boolean active;
  Path file;
  String identity;
  String name = "";
  Map<String, String> overrides = new TreeMap<>();

  void activate(TreeScreen t) {
    if (active) return;
    active = true;
    for (TreeScreen tab : t.tabs) {
      if (tab.initial != null) overrides.put(tab.root, tab.initial.id());
      tab.initial = null;
      tab.undo.clear();
      tab.redo.clear();
    }
  }

  TreeScreen overview(TreeScreen t) {
    activate(t);
    if (board == null) {
      board = new TreeScreen(t.previous, t.c, t.tabs.getFirst().root, null);
      board.combined = true;
      board.tabs = t.tabs;
    }
    return board;
  }

  static Map<String, Long> goals(TreeScreen t) {
    var goals = new LinkedHashMap<String, Long>();
    for (var tab : t.tabs) goals.merge(tab.root, (long) tab.count, Math::addExact);
    return goals;
  }

  Doc capture(TreeScreen t, String title, boolean portable) throws IOException {
    var level = Minecraft.getInstance().level;
    var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
    List<Goal> rows = new ArrayList<>();
    var choices = new TreeMap<>(overrides);
    for (TreeScreen tab : t.tabs) {
      var item = t.c.items.get(tab.root);
      var fluid = t.c.fluids.get(tab.root);
      if (item == null && fluid == null) throw new IOException("Недоступен тип цели");
      rows.add(
          new Goal(
              item == null ? null : ItemStack.CODEC.encodeStart(ops, item).getOrThrow(),
              fluid == null ? null : FluidStack.CODEC.encodeStart(ops, fluid).getOrThrow(),
              tab.count,
              Layout.of(tab)));
      if (tab.initial != null) choices.put(tab.root, tab.initial.id());
    }
    if (portable) {
      var plan = Planner.solveMany(t.c, goals(t), Map.of());
      var keys = new TreeSet<>(plan.need.keySet());
      for (var recipe : plan.steps.values()) {
        var source = t.c.originals.getOrDefault(recipe.id(), recipe);
        for (var i : source.inputs()) keys.add(i.key());
      }
      for (String key : keys) {
        String value = t.c.chosen(key);
        if (value != null) choices.putIfAbsent(key, value);
      }
    }
    boolean favorite = !portable && file != null && Files.exists(file) && read(file).favorite;
    return new Doc(1, title, favorite, rows, choices, Layout.of(board));
  }

  void save(TreeScreen t, String title, boolean portable, boolean copy) throws IOException {
    title = title.strip();
    if (title.isEmpty()) throw new IOException("Задайте имя");
    activate(t);
    Path path =
        portable || copy || file == null
            ? directory(portable).resolve("CraftGraph-" + UUID.randomUUID() + ".json")
            : file;
    Doc doc = capture(t, title, portable);
    write(path, doc);
    if (!portable) {
      name = title;
      Orders.key(t);
      boolean fresh = file == null;
      file = path;
      Orders.saved(t, copy && !fresh);
    }
  }

  static TreeScreen restore(TreeScreen source, Entry e, boolean imported) throws IOException {
    var board = decode(source, read(e.path), imported ? null : e.path);
    if (board.tabs.size() == 1 && !board.edit.restored && board.tabs.getFirst().edit.restored)
      return board.tabs.getFirst();
    return board;
  }

  static TreeScreen fromSnapshot(TreeScreen source, Doc d) throws IOException {
    return decode(source, d, null);
  }

  private static TreeScreen decode(TreeScreen source, Doc d, Path projectFile) throws IOException {
    var ops =
        Minecraft.getInstance().level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
    Catalog c = new Catalog();
    var work = c.project;
    work.active = true;
    work.overrides.putAll(d.overrides);
    work.name = d.name;
    work.file = projectFile;
    List<TreeScreen> tabs = new ArrayList<>();
    for (Goal g : d.goals) {
      String key =
          g.item != null
              ? c.item(ItemStack.CODEC.parse(ops, g.item).getOrThrow())
              : c.fluid(FluidStack.CODEC.parse(ops, g.fluid).getOrThrow());
      if (key.isEmpty()) throw new IOException();
      var tab = new TreeScreen(source.previous, c, key, null);
      tab.tabs = tabs;
      tab.count = g.count;
      g.layout.apply(tab);
      tabs.add(tab);
    }
    var board = work.overview(tabs.getFirst());
    d.overview.apply(board);
    return board;
  }
}
