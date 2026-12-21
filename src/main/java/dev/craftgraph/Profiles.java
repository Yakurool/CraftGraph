package dev.craftgraph;

import com.google.gson.*;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

final class Profiles {
  private static final Gson JSON =
      new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
  private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("craftgraph.json");

  static final class Data {
    Set<String> local = new TreeSet<>();
    Map<String, Map<String, String>> choices = new TreeMap<>();
    boolean hideDone;
    Map<String, Progress> progress = new TreeMap<>();
    Map<String, Edit72.Camera> cameras = new LinkedHashMap<>();
    Map<String, Integer> options = new TreeMap<>();
    Set<String> stars = new TreeSet<>();
    Map<String, Map<String, Integer>> presets = new TreeMap<>();
    int opacity = 92, scale = 100, x = -1, y = -1;
    Set<String> recipeStars = new TreeSet<>();
    Map<String, List<Pin71.Saved>> savedPins = new HashMap<>();
    boolean inventory = true;
    Map<String, Integer> storage = new TreeMap<>();
    int preset = 1, corner = 1, rows = 6;
    boolean hud = true;
    Set<String> disabledCosts = new TreeSet<>();
  }

  static Data data = load();
  static String error = "";

  private static Data load() {
    if (Files.exists(FILE))
      try {
        Data d = JSON.fromJson(Files.readString(FILE), Data.class);
        if (d != null && d.local != null && d.choices != null) {
          if (d.storage == null) d.storage = new TreeMap<>();
          if (d.cameras == null) d.cameras = new LinkedHashMap<>();
          if (d.options == null) d.options = new TreeMap<>();
          if (d.presets == null) d.presets = new TreeMap<>();
          Palette71.upgrade(d.options);
          d.presets.values().forEach(Palette71::upgrade);
          d.preset = Math.clamp(d.preset, 0, 5);
          d.corner = Math.clamp(d.corner, 0, 3);
          d.opacity = Math.clamp(d.opacity, 30, 100);
          d.scale = Math.clamp(d.scale, 60, 150);
          d.rows = Math.clamp(d.rows, 2, 12);
          return d;
        }
      } catch (Exception e) {
        LogUtils.getLogger().warn("CraftGraph config", e);
      }
    return new Data();
  }

  static String world() {
    var mc = Minecraft.getInstance();
    if (mc.getSingleplayerServer() != null)
      return "world/"
          + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).normalize().getFileName();
    return "server/" + (mc.getCurrentServer() == null ? "local" : mc.getCurrentServer().ip);
  }

  static boolean local() {
    return data.local.contains(world());
  }

  static Map<String, String> values() {
    return data.choices.computeIfAbsent(local() ? world() : "global", x -> new TreeMap<>());
  }

  static void toggle() {
    String key = world();
    if (!data.local.remove(key)) {
      data.choices.putIfAbsent(key, new TreeMap<>(values()));
      data.local.add(key);
    }
    save();
  }

  static void choose(String item, String id) {
    if (id == null) values().remove(item);
    else values().put(item, id);
    save();
  }

  static void save() {
    try {
      Path tmp = FILE.resolveSibling("craftgraph.json.tmp");
      Files.writeString(tmp, JSON.toJson(data));
      try {
        Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException e) {
        Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
      }
      error = "";
    } catch (Exception e) {
      error = "Не удалось сохранить выбор";
      LogUtils.getLogger().error("CraftGraph save", e);
    }
  }
}
