package dev.craftgraph;

import static dev.craftgraph.StockWire.*;

import com.google.gson.*;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@EventBusSubscriber(modid = "craftgraph")
public final class StockServer {
  static class Policy {
    boolean enabled = true, operatorsOnly = false, allowAuto = true;
    int maxContainers = 16;
  }

  static Policy policy = new Policy();
  static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
  static final Map<UUID, Session> sessions = new HashMap<>();
  static final String TAG = "CraftGraphPinned";

  static boolean logged;

  static void problem(Throwable t) {
    if (!logged) {
      logged = true;
      LogUtils.getLogger().warn("CraftGraph storage adapter unavailable", t);
    }
  }

  static final class Session {
    int mode = OFF, last = -100, menuId = -1, lastSent = -200;
    BlockPos click;
    int clickTick;
    List<Store.Port> current = List.of();
    LinkedHashMap<String, Store.Port> live = new LinkedHashMap<>();
    Set<String> remembered = new LinkedHashSet<>();
    String dimension = "", previous = "";

    Session(ServerPlayer player) {
      var list = player.getPersistentData().getList(TAG, Tag.TAG_STRING);
      for (int i = 0; i < Math.min(96, list.size()); i++) remembered.add(list.getString(i));
      dimension = dimension(player);
    }

    void save(ServerPlayer p) {
      ListTag list = new ListTag();
      for (String id : remembered) list.add(StringTag.valueOf(id));
      p.getPersistentData().put(TAG, list);
    }
  }

  static String dimension(ServerPlayer p) {
    return p.level().dimension().location().toString();
  }

  static String key(ServerPlayer p, String pos) {
    return dimension(p) + "/" + pos;
  }

  static boolean allowed(ServerPlayer p) {
    return policy.enabled
        && (!policy.operatorsOnly || p.hasPermissions(2))
        && !p.isSpectator()
        && p.isAlive();
  }

  static boolean connected(ServerPlayer p) {
    return p.connection != null && NetworkRegistry.hasChannel(p.connection, Report.TYPE.id());
  }

  static Session session(ServerPlayer p) {
    var s = sessions.computeIfAbsent(p.getUUID(), id -> new Session(p));
    if (!s.dimension.equals(dimension(p))) {
      s.live.clear();
      s.current = List.of();
      s.click = null;
      s.dimension = dimension(p);
      s.previous = "";
    }
    return s;
  }

  @SubscribeEvent
  public static void start(ServerStartingEvent e) {
    sessions.clear();
    var file = FMLPaths.CONFIGDIR.get().resolve("craftgraph-storage.json");
    try {
      if (Files.notExists(file)) Files.writeString(file, JSON.toJson(new Policy()));
      policy = Objects.requireNonNull(JSON.fromJson(Files.readString(file), Policy.class));
      policy.maxContainers = Math.clamp(policy.maxContainers, 1, 32);
    } catch (Exception ex) {
      policy = new Policy();
      policy.enabled = false;
      LogUtils.getLogger().warn("CraftGraph storage configuration invalid", ex);
    }
  }

  @SubscribeEvent
  public static void stop(ServerStoppedEvent e) {
    sessions.clear();
  }

  @SubscribeEvent
  public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) sessions.remove(p.getUUID());
  }

  @SubscribeEvent
  public static void clone(PlayerEvent.Clone e) {
    if (e.getEntity() instanceof ServerPlayer p) {
      p.getPersistentData()
          .put(TAG, e.getOriginal().getPersistentData().getList(TAG, Tag.TAG_STRING).copy());
      var s = sessions.get(p.getUUID());
      if (s != null) {
        s.live.clear();
        s.current = List.of();
        s.previous = "";
        s.last = -100;
        s.lastSent = -200;
      }
    }
  }

  // A click is only a hint to find the two backing halves of a CompoundContainer.
  // Never accept target coordinates or an inventory supplied by a client.
  @SubscribeEvent
  public static void clicked(PlayerInteractEvent.RightClickBlock e) {
    if (e.getEntity() instanceof ServerPlayer p && connected(p)) {
      var s = session(p);
      s.click = e.getPos().immutable();
      s.clickTick = p.tickCount;
    }
  }

  static boolean supported(BaseContainerBlockEntity be) {
    return be.getClass() == ChestBlockEntity.class
        || be.getClass() == TrappedChestBlockEntity.class
        || be.getClass() == BarrelBlockEntity.class
        || be.getClass() == ShulkerBoxBlockEntity.class;
  }

  static boolean nearby(ServerPlayer p, BaseContainerBlockEntity be) {
    var level = p.serverLevel();
    var pos = be.getBlockPos();
    if (be.isRemoved()
        || be.getLevel() != level
        || !level.hasChunkAt(pos)
        || level.getBlockEntity(pos) != be
        || !pos.closerToCenterThan(p.position(), 8.0)
        || !be.stillValid(p)) return false;
    if (be instanceof RandomizableContainerBlockEntity loot && loot.getLootTable() != null)
      return false;
    return true;
  }

  static boolean accessible(ServerPlayer p, BaseContainerBlockEntity be) {
    return nearby(p, be) && be.canOpen(p);
  }

  static List<BaseContainerBlockEntity> resolve(
      ServerPlayer p, Session s, AbstractContainerMenu menu) {
    if (!allowed(p) || !menu.stillValid(p) || menu.slots.isEmpty()) return List.of();
    Container c = menu.getSlot(0).container;
    if (!(menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu)) return List.of();
    if (c instanceof BaseContainerBlockEntity be && supported(be) && accessible(p, be))
      return List.of(be);
    if (!(c instanceof CompoundContainer pair)
        || s.click == null
        || p.tickCount - s.clickTick > 8
        || !p.level().hasChunkAt(s.click)) return List.of();
    if (!(p.level().getBlockEntity(s.click) instanceof ChestBlockEntity a) || !pair.contains(a))
      return List.of();
    var state = a.getBlockState();
    if (!(state.getBlock() instanceof ChestBlock)
        || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return List.of();
    var other = s.click.relative(ChestBlock.getConnectedDirection(state));
    if (!p.level().hasChunkAt(other)
        || !(p.level().getBlockEntity(other) instanceof ChestBlockEntity b)
        || !supported(a)
        || !supported(b)
        || !pair.contains(b)
        || !accessible(p, a)
        || !accessible(p, b)) return List.of();
    return List.of(a, b);
  }

  @SubscribeEvent
  public static void open(PlayerContainerEvent.Open e) {
    if (!(e.getEntity() instanceof ServerPlayer p) || !connected(p)) return;
    var s = session(p);
    s.current = Store.resolve(p, s, e.getContainer());
    s.menuId = e.getContainer().containerId;
    if (s.mode != OFF && !s.current.isEmpty()) {
      if (s.mode == AUTO && policy.allowAuto) link(p, s, true);
      else
        for (var be : s.current)
          if (s.remembered.contains(key(p, be.id())) && s.live.size() < policy.maxContainers)
            s.live.put(be.id(), be);
      send(p, s, true);
    }
  }

  @SubscribeEvent
  public static void close(PlayerContainerEvent.Close e) {
    if (!(e.getEntity() instanceof ServerPlayer p)) return;
    var s = sessions.get(p.getUUID());
    if (s != null && s.menuId == e.getContainer().containerId) {
      s.current = List.of();
      s.menuId = -1;
      if (s.mode != OFF && connected(p)) send(p, s, true);
    }
  }

  static boolean selected(Session s) {
    return !s.current.isEmpty() && s.current.stream().allMatch(b -> s.live.containsKey(b.id()));
  }

  static void link(ServerPlayer p, Session s, boolean add) {
    long extra = s.current.stream().filter(be -> !s.live.containsKey(be.id())).count();
    if (add && s.live.size() + extra > policy.maxContainers) {
      info(p, "Достигнут лимит хранилищ");
      return;
    }
    for (var be : s.current) {
      String pos = be.id();
      String id = key(p, pos);
      if (add) {
        if (be.network()) s.live.putFirst(pos, be);
        else s.live.put(pos, be);
        if (s.mode == MANUAL) {
          s.remembered.add(id);
          while (s.remembered.size() > 96) s.remembered.remove(s.remembered.iterator().next());
        }
      } else {
        s.live.remove(pos);
        s.remembered.remove(id);
      }
    }
    s.save(p);
  }

  static void info(ServerPlayer p, String text) {
    p.displayClientMessage(
        net.minecraft.network.chat.Component.literal("CraftGraph • " + text), true);
  }

  static void request(ServerPlayer p, Request packet) {
    if (!connected(p)) return;
    var s = session(p);
    int action = packet.action();
    if (action < 0 || action > PRIORITY || p.tickCount - s.last < 2) return;
    s.last = p.tickCount;
    if (!allowed(p)) {
      s.mode = OFF;
      s.live.clear();
      send(p, s, true);
      return;
    }
    if (action <= AUTO) {
      int next = action == AUTO && !policy.allowAuto ? MANUAL : action;
      if (s.mode != next) {
        s.live
            .entrySet()
            .removeIf(
                e -> next == OFF || next == MANUAL && !s.remembered.contains(key(p, e.getKey())));
        s.mode = next;
      }
    } else if (action == PRIORITY) {
      int index = packet.menu();
      if (index < 0 || index >= s.live.size()) return;
      var port = new ArrayList<>(s.live.values()).get(index);
      s.live.putFirst(port.id(), port);
    } else if (action == RESET) {
      s.remembered.clear();
      s.live.clear();
      s.save(p);
    } else if (action == TOGGLE && s.mode == MANUAL) {
      if (s.current.isEmpty()
          || packet.menu() != s.menuId
          || p.containerMenu.containerId != s.menuId
          || !p.containerMenu.stillValid(p)
          || !s.current.stream().allMatch(be -> be.valid(p))) return;
      link(p, s, !selected(s));
    }
    send(p, s, true);
  }

  @SubscribeEvent
  public static void tick(PlayerTickEvent.Post e) {
    if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
    var s = sessions.get(p.getUUID());
    if (s != null && s.mode != OFF && connected(p)) send(p, session(p), false);
  }

  // Only previously opened physical inventories in the current dimension are eligible.
  // Recheck identity, access and distance on each update without loading chunks.
  static void send(ServerPlayer p, Session s, boolean force) {
    if (!allowed(p)) {
      s.mode = OFF;
      s.live.clear();
      s.current = List.of();
    }
    s.live.entrySet().removeIf(e -> e.getValue().removed(p));
    var data = new JsonObject();
    data.addProperty("mode", s.mode);
    data.addProperty("allowed", allowed(p));
    data.addProperty("auto", policy.allowAuto);
    data.addProperty("limit", policy.maxContainers);
    data.addProperty("menu", s.current.isEmpty() ? -1 : s.menuId);
    data.addProperty("linked", selected(s));
    data.addProperty("dimension", s.dimension);
    var sources = new JsonArray();
    var batch = new StoreBatch(p);
    int active = 0;
    Set<Object> used = new HashSet<>();
    // Do not add a storage bus and the same chest a second time.
    boolean exclusive = false;
    for (var port : s.live.values()) {
      var source = new JsonObject();
      source.addProperty(
          "pos", port.block() == null ? "С собой" : port.block().getBlockPos().toShortString());
      source.addProperty("name", port.name());
      source.addProperty("network", port.network());
      source.addProperty("available", false);
      batch.source = sources.size();
      batch.entries.clear();
      sources.add(source);
      try {
        if (!port.valid(p)) continue;
        var identity = port.identity();
        boolean duplicate = used.contains(identity);
        var reading = port;
        boolean independent = false;
        if (!exclusive && !duplicate) {
          try {
            reading = port.prepare(p, s.live.values());
            independent = reading.independent();
          } catch (RuntimeException | LinkageError error) {
            problem(error);
          }
        }
        if (exclusive || duplicate || !independent && active > 0) {
          source.addProperty("excluded", true);
          source.addProperty("reason", duplicate ? "duplicate" : "overlap");
          continue;
        }
        int checkpoint = batch.stacks.size();
        try {
          reading.read(batch);
        } catch (RuntimeException | LinkageError error) {
          while (batch.stacks.size() > checkpoint) batch.stacks.remove(batch.stacks.size() - 1);
          throw error;
        }
        used.add(identity);
        exclusive = !independent;
        if (exclusive) source.addProperty("reason", "exclusive");
        source.addProperty("available", true);
        active++;
      } catch (RuntimeException | LinkageError ex) {
        problem(ex);
        batch.partial = true;
      }
    }
    data.add("sources", sources);
    data.add("stacks", batch.stacks);
    data.addProperty("active", active);
    data.addProperty("partial", batch.partial);
    String json = data.toString();
    if (json.length() > 100000) {
      data.add("stacks", new JsonArray());
      data.addProperty("partial", true);
      json = data.toString();
    }
    if (force || !s.previous.equals(json) || p.tickCount - s.lastSent >= 100) {
      PacketDistributor.sendToPlayer(p, new Report(json));
      s.previous = json;
      s.lastSent = p.tickCount;
    }
  }
}
