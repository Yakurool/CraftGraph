package dev.craftgraph;

import java.nio.file.*;
import java.util.*;
import net.neoforged.fml.loading.FMLPaths;

/** A world has its own recovery copy. Never overwrite the original project on exit. */
final class Session73 {
  record Snapshot(
      Project.Doc doc,
      int active,
      boolean localProject,
      String source,
      String identity,
      List<String> initial,
      List<Set<String>> collapsed,
      List<String> selections) {}

  // Retain undo/redo and object identity while the same world is open.
  static TreeScreen live;

  static Path path() {
    return FMLPaths.CONFIGDIR
        .get()
        .resolve("craftgraph/sessions")
        .resolve(Catalog.digest(Profiles.world()) + ".json");
  }

  static boolean enabled() {
    return Options.on("resumeTree") && Client.mc.level != null;
  }

  static boolean save(TreeScreen t) {
    live = enabled() && !t.tabs.isEmpty() ? t : null;
    if (!enabled()) return true;
    try {
      Path dest = path();
      if (t.tabs.isEmpty()) {
        Files.deleteIfExists(dest);
        return true;
      }
      var p = t.c.project;
      String name = p.name.isBlank() ? "Последнее дерево" : p.name;
      var snapshot =
          new Snapshot(
              p.capture(t, name, false),
              t.combined ? -1 : t.tabs.indexOf(t),
              p.active,
              p.file == null ? null : p.file.getFileName().toString(),
              p.identity,
              t.tabs.stream().map(tab -> tab.initial == null ? "" : tab.initial.id()).toList(),
              t.tabs.stream().map(tab -> Set.copyOf(tab.closed)).toList(),
              t.tabs.stream().map(tab -> Objects.toString(tab.selected, "")).toList());
      String content = Project.JSON.toJson(snapshot);
      if (content.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > Project.LIMIT)
        throw new java.io.IOException("Превышен размер сеанса");
      Files.createDirectories(dest.getParent());
      Path temp = Files.createTempFile(dest.getParent(), "session-", ".tmp");
      try {
        Files.writeString(temp, content);
        try {
          Files.move(
              temp, dest, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
          Files.move(temp, dest, StandardCopyOption.REPLACE_EXISTING);
        }
      } finally {
        Files.deleteIfExists(temp);
      }
      return true;
    } catch (Exception | LinkageError ex) {
      Client.LOG.warn("CraftGraph session save", ex);
      Client.message("Не удалось сохранить сеанс");
      return false;
    }
  }

  static TreeScreen resume(TreeScreen fresh) {
    if (!enabled()) return fresh;
    try {
      if (live != null && !live.tabs.isEmpty()) {
        var current = live;
        for (var tab : current.tabs) tab.previous = fresh.previous;
        current.previous = fresh.previous;
        if (current.c.project.board != null) current.c.project.board.previous = fresh.previous;
        if (fresh.root.isEmpty()) return current;
        var match = current.root.equals(fresh.root) && !current.combined ? current
            : current.tabs.stream().filter(tab -> tab.root.equals(fresh.root)).findFirst().orElse(null);
        if (match == null && current.tabs.size() >= 24) {
          Client.message("Открыто 24 вкладки • закройте одну для новой цели");
          return current;
        }
        var c = current.c;
        c.items.putAll(fresh.c.items);
        c.fluids.putAll(fresh.c.fluids);
        c.extra.putAll(fresh.c.extra);
        c.pinned.putAll(fresh.c.pinned);
        c.industry.putAll(fresh.c.industry);
        c.variants.putAll(fresh.c.variants);
        c.layouts.putAll(fresh.c.layouts);
        c.costs.putAll(fresh.c.costs);
        c.cache.remove(fresh.root);
        if (match == null) {
          match = new TreeScreen(fresh.previous, c, fresh.root, fresh.initial);
          match.tabs = current.tabs;
          current.tabs.add(match);
        } else if (fresh.initial != null) {
          match.initial = fresh.initial;
        }
        return match;
      }
      var file = path();
      if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > Project.LIMIT)
        return fresh;
      Snapshot saved = Project.JSON.fromJson(Files.readString(file), Snapshot.class);
      var doc = saved.doc;
      if (doc.version() != 1
          || doc.goals().isEmpty()
          || doc.goals().size() > 24
          || doc.goals().stream().anyMatch(a -> a.count() < 1 || a.count() > 9999999)) return fresh;
      var board = Project.fromSnapshot(fresh, doc);
      var p = board.c.project;
      p.active = saved.localProject;
      p.identity = saved.identity;
      if (!p.active) {
        p.overrides.clear();
        p.name = "";
      }
      if (p.active
          && saved.source != null
          && saved.source.matches("CraftGraph-[0-9a-fA-F-]+[.]json")) {
        Path path = Project.directory(false).resolve(saved.source);
        if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) p.file = path;
      }
      TreeScreen match = null;
      for (int i = 0; i < board.tabs.size(); i++) {
        TreeScreen tab = board.tabs.get(i);
        if (tab.root.equals(fresh.root) && (match == null || i == saved.active)) match = tab;
        tab.closed.addAll(saved.collapsed.get(i));
        if (!saved.selections.get(i).isBlank()) tab.selected = saved.selections.get(i);
        String rid = saved.initial.get(i);
        if (!rid.isEmpty() && tab.c.chosen(tab.root) == null)
          tab.initial =
              tab.c.recipes(tab.root).stream()
                  .filter(r -> rid.equals(r.id()))
                  .findFirst()
                  .orElse(null);
      }
      if (fresh.root.isEmpty())
        return saved.active >= 0 && saved.active < board.tabs.size()
            ? board.tabs.get(saved.active)
            : board;
      if (match != null) {
        if (fresh.initial != null
            && match.initial != null
            && !fresh.initial.id().equals(match.initial.id())) {
          var id = fresh.initial.id();
          var updated =
              match.c.recipes(match.root).stream().filter(r -> id.equals(r.id())).findFirst();
          if (updated.isPresent()) {
            if (match.expanded.remove(match.initial.id())) match.expanded.add(id);
            match.initial = updated.get();
          }
        }
        return match;
      }
      if (board.tabs.size() >= 24) {
        Client.message("Открыто 24 вкладки • закройте одну для новой цели");
        return saved.active >= 0 ? board.tabs.get(saved.active) : board;
      }
      // Open a newly requested item in its own tab without changing existing goals.
      var newTab = new TreeScreen(fresh.previous, board.c, fresh.root, null);
      board.c.items.putAll(fresh.c.items);
      board.c.fluids.putAll(fresh.c.fluids);
      board.c.extra.putAll(fresh.c.extra);
      if (fresh.initial != null) {
        var id = fresh.initial.id();
        newTab.initial =
            board.c.recipes(fresh.root).stream()
                .filter(r -> id.equals(r.id()))
                .findFirst()
                .orElse(null);
        if (newTab.initial == null) return fresh;
      }
      if (p.active && newTab.initial != null) {
        p.overrides.put(fresh.root, newTab.initial.id());
        newTab.initial = null;
      }
      newTab.tabs = board.tabs;
      board.tabs.add(newTab);
      return newTab;
    } catch (Exception | LinkageError ex) {
      Client.LOG.warn("CraftGraph session restore", ex);
      Client.message("Сеанс недоступен • открыто новое дерево");
      return fresh;
    }
  }
}
