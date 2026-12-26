package dev.craftgraph;

import java.util.*;
import net.minecraft.client.Minecraft;

/** A client-only snapshot stores goals and choices, never a saved inventory. */
final class Pin71 {
  record Saved(Project.Doc doc, int index, String identity, boolean active, String initial) {}

  static String world = "";
  static boolean restoring;
  static int delay;

  static void leave() {
    world = "";
    delay = 0;
  }

  static void tick() {
    if (Minecraft.getInstance().player == null) return;
    String id = Profiles.world();
    if (!id.equals(world)) {
      B2.refresh();
      world = id;
      delay = 100;
    }
    if (delay <= 0 || --delay != 0) return;
    if (Tracker.activeTab == null && Options.on("modern") && Session73.enabled()
        && java.nio.file.Files.isRegularFile(Session73.path())) {
      try {
        var current = Session73.resume(new TreeScreen(null, new Catalog(), "", null));
        if (!current.root.isEmpty()) {
          var mc = Minecraft.getInstance();
          current.init(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
          Session73.live = current;
          restoring = true;
          Tracker.follow(current);
        }
      } catch (RuntimeException | LinkageError ex) {
        Client.LOG.warn("CraftGraph active tab", ex);
      } finally {
        restoring = false;
      }
    }
    if (!Options.on("restorePins") || !Tracker.pins.isEmpty()) return;
    var snapshots = Profiles.data.savedPins.get(id);
    if (snapshots == null || snapshots.isEmpty()) return;
    restoring = true;
    try {
      for (var s : snapshots.stream().limit(4).toList()) {
        try {
          if (s.doc() == null || s.doc().goals().size() > 24 || s.doc().goals().isEmpty()) continue;
          var source = new TreeScreen(null, new Catalog(), "", null);
          var board = Project.fromSnapshot(source, s.doc());
          var t = s.index() < 0 ? board : board.tabs.get(s.index());
          var current = Tracker.activeTab;
          if (current != null && s.identity() != null
              && s.identity().equals(current.c.project.identity)
              && current.tabs.stream().map(tab -> tab.root).toList()
                  .equals(board.tabs.stream().map(tab -> tab.root).toList())) {
            var match = s.index() < 0 ? current.c.project.board : current.tabs.get(s.index());
            if (match != null) {
              if (!Tracker.pins.contains(match)) Tracker.pins.add(match);
              continue;
            }
          }
          t.c.project.active = s.active();
          t.c.project.identity = s.identity();
          if (!s.active()) t.c.project.overrides.clear();
          if (s.initial() != null)
            t.initial =
                t.c.recipes(t.root).stream()
                    .filter(r -> s.initial().equals(r.id()))
                    .findFirst()
                    .orElse(null);
          if (!t.combined && t.c.recipes(t.root).isEmpty()) continue;
          var mc = Minecraft.getInstance();
          t.init(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
          Tracker.pins.add(t);
        } catch (Exception | LinkageError ex) {
          Client.LOG.warn("CraftGraph skipped unavailable goal", ex);
        }
      }
      if (!Tracker.pins.isEmpty()) Tracker.update(true);
    } finally {
      restoring = false;
    }
  }

  static void remember() {
    if (restoring || Minecraft.getInstance().level == null) return;
    if (!Options.on("restorePins")) {
      if (Profiles.data.savedPins.remove(Profiles.world()) != null) Profiles.save();
      return;
    }
    String id = Profiles.world();
    if (id.isBlank()) return;
    // Ignore transient empty state until saved goals have been restored.
    if (Tracker.pins.isEmpty() && (delay > 0 || !id.equals(world))) return;
    var list = new ArrayList<Saved>();
    try {
      for (var t : Tracker.pins) {
        var w = t.c.project;
        var doc = w.capture(t, w.name.isBlank() ? "Закреплённая цель" : w.name, false);
        // Detach mutable layout and recipe maps before profiles are serialized.
        doc = Project.JSON.fromJson(Project.JSON.toJson(doc), Project.Doc.class);
        list.add(
            new Saved(
                doc,
                t.combined ? -1 : t.tabs.indexOf(t),
                Orders.key(t).substring(id.length() + 1),
                w.active,
                t.initial == null ? null : t.initial.id()));
      }
      if (!Project.JSON.toJson(list).equals(Project.JSON.toJson(Profiles.data.savedPins.get(id)))) {
        if (list.isEmpty()) Profiles.data.savedPins.remove(id);
        else Profiles.data.savedPins.put(id, list);
        Profiles.save();
      }
    } catch (Exception | LinkageError ex) {
      Client.LOG.warn("CraftGraph HUD snapshot", ex);
    }
  }
}
