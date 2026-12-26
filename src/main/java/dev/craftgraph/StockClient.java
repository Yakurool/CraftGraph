package dev.craftgraph;

import static dev.craftgraph.StockWire.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@EventBusSubscriber(modid = "craftgraph", value = Dist.CLIENT)
public final class StockClient {
  record Source(
      String name, String pos, boolean active, boolean excluded, boolean network, String reason) {
    BlockPos location() {
      try {
        var v = pos.split(", *");
        return new BlockPos(Integer.parseInt(v[0]), Integer.parseInt(v[1]), Integer.parseInt(v[2]));
      } catch (RuntimeException e) {
        return null;
      }
    }
  }

  record Entry(int index, ItemStack item, FluidStack fluid, long count) {
    String key(Catalog c) {
      return item != null ? c.item(item) : c.fluid(fluid);
    }
  }

  static List<Entry> contents = List.of();

  static void first(int index) {
    if (supported()) PacketDistributor.sendToServer(new Request(PRIORITY, index));
  }

  static final Minecraft mc = Minecraft.getInstance();
  static int mode, menu = -1, active, limit, ticks, arrival;
  static boolean allowed, automatic, linked, partial, ready;
  static String dimension = "", last = "";
  static List<Source> sources = List.of();
  static List<ItemStack> stacks = List.of();

  static boolean supported() {
    return mc.getConnection() != null
        && NetworkRegistry.hasChannel(mc.getConnection(), Request.TYPE.id());
  }

  static String dimension() {
    return mc.level == null ? "" : mc.level.dimension().location().toString();
  }

  static void clear() {
    mode = active = 0;
    menu = -1;
    dimension = last = "";
    partial = linked = ready = allowed = automatic = false;
    stacks = List.of();
    contents = List.of();
    sources = List.of();
    ticks = arrival = 0;
    Session73.live = null;
    Pin71.leave();
    Tracker.stop();
    Locator.clear();
  }

  @SubscribeEvent
  public static void login(ClientPlayerNetworkEvent.LoggingIn e) {
    clear();
    StockWire.receiver = StockClient::receive;
  }

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
    clear();
    StockWire.receiver = x -> {};
  }

  static void receive(String json) {
    if (mc.level == null || mc.player == null) return;
    try {
      var data = JsonParser.parseString(json).getAsJsonObject();
      String world = data.get("dimension").getAsString();
      if (!world.equals(dimension())) return;
      arrival = ticks;
      if (last.equals(json)) return;
      List<Source> containers = new ArrayList<>();
      List<ItemStack> items = new ArrayList<>();
      var ops = mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
      for (var it : data.getAsJsonArray("sources")) {
        var obj = it.getAsJsonObject();
        containers.add(
            new Source(
                obj.get("name").getAsString(),
                obj.get("pos").getAsString(),
                obj.get("available").getAsBoolean(),
                obj.has("excluded"),
                obj.get("network").getAsBoolean(),
                obj.has("reason") ? obj.get("reason").getAsString() : ""));
      }
      boolean missed = data.get("partial").getAsBoolean();
      List<Entry> entries = new ArrayList<>();
      for (var it : data.getAsJsonArray("stacks")) {
        var row = it.getAsJsonArray();
        int index = row.get(0).getAsInt();
        long n = row.get(1).getAsLong();
        if (n <= 0 || index < 0 || index >= containers.size() || !containers.get(index).active()) {
          missed = true;
          continue;
        }
        var key = row.get(3);
        if (row.get(2).getAsBoolean()) {
          FluidStack f =
              key.isJsonPrimitive()
                  ? new FluidStack(
                      BuiltInRegistries.FLUID.get(ResourceLocation.parse(key.getAsString())), 1)
                  : FluidStack.CODEC.parse(ops, key).getOrThrow();
          if (f.isEmpty()) {
            missed = true;
            continue;
          }
          entries.add(new Entry(index, null, f, n));
        } else {
          ItemStack stack =
              key.isJsonPrimitive()
                  ? new ItemStack(
                      BuiltInRegistries.ITEM.get(ResourceLocation.parse(key.getAsString())))
                  : ItemStack.CODEC.parse(ops, key).getOrThrow();
          if (stack.isEmpty()) {
            missed = true;
            continue;
          }
          items.add(stack.copyWithCount((int) Math.min(Integer.MAX_VALUE, n)));
          entries.add(new Entry(index, stack, null, n));
        }
      }
      contents = List.copyOf(entries);
      mode = data.get("mode").getAsInt();
      menu = data.get("menu").getAsInt();
      active = data.get("active").getAsInt();
      limit = data.get("limit").getAsInt();
      linked = data.get("linked").getAsBoolean();
      automatic = data.get("auto").getAsBoolean();
      allowed = data.get("allowed").getAsBoolean();
      partial = missed;
      dimension = world;
      stacks = List.copyOf(items);
      sources = List.copyOf(containers);
      last = json;
      ready = true;
    } catch (RuntimeException e) {
      stacks = List.of();
      contents = List.of();
      partial = true;
      last = "";
      Client.LOG.warn("CraftGraph storage report", e);
    }
  }

  static void send(int action) {
    if (mc.player == null || !supported()) return;
    if (action >= OFF && action <= AUTO) {
      Profiles.data.storage.put(Profiles.world(), action);
      Profiles.save();
      if (action == OFF) {
        stacks = List.of();
        contents = List.of();
      }
    }
    PacketDistributor.sendToServer(new Request(action, mc.player.containerMenu.containerId));
  }

  static boolean valid() {
    return ready
        && mode != OFF
        && allowed
        && dimension.equals(dimension())
        && ticks - arrival < 160;
  }

  static void merge(Catalog c, Map<String, Long> totals) {
    if (!valid()) return;
    for (var e : contents) totals.merge(e.key(c), e.count(), Ledger::plus);
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post e) {
    if (mc.player == null || mc.level == null || mc.isPaused()) return;
    ticks++;
    Pin71.tick();
    if (supported() && (ticks == 10 || ticks % 60 == 0 && !ready)) {
      int want = Profiles.data.storage.getOrDefault(Profiles.world(), OFF);
      PacketDistributor.sendToServer(new Request(Math.clamp(want, 0, 2), -1));
    }
    if (!dimension.isEmpty() && !dimension.equals(dimension())) {
      last = dimension = "";
      Locator.clear();
      stacks = List.of();
      contents = List.of();
      sources = List.of();
      active = 0;
      menu = -1;
      ready = false;
      send(REFRESH);
    }
    if (ticks % 20 == 0 && mode != OFF && ticks - arrival >= 160) send(REFRESH);
    if (ticks % Options.get("tick") == 0) Tracker.update(false);
    while (StockKeys.toggle.consumeClick()) {
      Profiles.data.hud = !Profiles.data.hud;
      Profiles.save();
    }
    while (StockKeys.interact.consumeClick())
      if (mc.screen == null && Mini.active()) mc.setScreen(new Mini(null));
    while (StockKeys.options.consumeClick())
      if (mc.screen == null) mc.setScreen(new StockMenu(null));
  }

  static int linkX(AbstractContainerScreen<?> s) {
    return Math.max(4, s.getGuiLeft() + s.getXSize() - 103);
  }

  static int linkY(AbstractContainerScreen<?> s) {
    return Math.max(3, s.getGuiTop() - 23);
  }

  static boolean match(Object screen) {
    return valid()
        && mode == MANUAL
        && menu >= 0
        && screen instanceof AbstractContainerScreen<?> s
        && s.getMenu().containerId == menu;
  }

  static boolean hit(AbstractContainerScreen<?> s, double x, double y) {
    return x >= linkX(s) && x < linkX(s) + 103 && y >= linkY(s) && y < linkY(s) + 19;
  }

  @SubscribeEvent
  public static void draw(ScreenEvent.Render.Post e) {
    if (!match(e.getScreen())) return;
    var screen = (AbstractContainerScreen<?>) e.getScreen();
    int x = linkX(screen), y = linkY(screen);
    GuiGraphics g = e.getGuiGraphics();
    g.pose().pushPose();
    g.pose().translate(0, 0, 325);
    B2.title(g, x, y, 103, 19, linked || hit(screen, e.getMouseX(), e.getMouseY()));
    B2.icon(g, 7, x + 4, y + 3, TreeScreen.INK);
    g.drawString(mc.font, linked ? "Убрать склад" : "+ Хранилище", x + 21, y + 6, TreeScreen.INK);
    if (hit(screen, e.getMouseX(), e.getMouseY()))
      g.renderTooltip(
          mc.font,
          Component.literal(
              linked ? "Исключить из расчёта CraftGraph" : "Добавить в расчёт CraftGraph"),
          e.getMouseX(),
          e.getMouseY());
    g.pose().popPose();
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void click(ScreenEvent.MouseButtonPressed.Pre e) {
    if (match(e.getScreen())
        && hit((AbstractContainerScreen<?>) e.getScreen(), e.getMouseX(), e.getMouseY())
        && e.getButton() == 0) {
      e.setCanceled(true);
      send(TOGGLE);
    }
  }

  @SubscribeEvent
  public static void hud(RenderGuiEvent.Post e) {
    if (mc.player != null
        && mc.screen == null
        && !mc.options.hideGui
        && !mc.getDebugOverlay().showDebugScreen()) {
      if (Options.on("modern")) Mini.draw(e.getGuiGraphics(), -1, -1, false);
      else Tracker.draw(e.getGuiGraphics(), false);
    }
  }

  @SubscribeEvent
  public static void tint(ContainerScreenEvent.Render.Background e) {
    if (!Mini.active() || !Options.on("slots")) return;
    Mini.sync();
    var s = e.getContainerScreen();
    var g = e.getGuiGraphics();
    int col = (Options.get("slotAlpha") * 255 / 100 << 24) | Options.get("slot");
    for (var slot : s.getMenu().slots)
      if (slot.isActive()
          && slot.hasItem()
          && slot.container != mc.player.getInventory()
          && Mini.wanted.contains(Mini.t.c.item(slot.getItem()))) {
        int x = s.getGuiLeft() + slot.x, y = s.getGuiTop() + slot.y;
        g.fill(x, y, x + 16, y + 16, col);
      }
  }

  @SubscribeEvent
  public static void auto(ScreenEvent.Render.Post e) {
    if (Options.on("auto")
        && Mini.active()
        && e.getScreen() instanceof AbstractContainerScreen<?> s) {
      var g = e.getGuiGraphics();
      if (g.guiWidth() - s.getGuiLeft() - s.getXSize()
          > g.guiWidth() * Options.get("w1") * .01 + 10) Mini.draw(g, -1, -1, true);
    }
  }
}
