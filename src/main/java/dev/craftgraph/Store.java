package dev.craftgraph;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

final class Store {
  interface Sink {
    boolean room();

    void item(ItemStack stack, long n);

    void fluid(FluidStack fluid, long n);

    default void tanks(IFluidHandler h) {
      if (h == null) return;
      for (int i = 0; i < h.getTanks() && room(); i++) {
        var f = h.getFluidInTank(i);
        fluid(f, f.getAmount());
      }
    }
  }

  interface Port {
    BlockEntity block();

    default String id() {
      return Long.toString(block().getBlockPos().asLong());
    }

    String name();

    default boolean standaloneDrawer() {
      return false;
    }

    default Port prepare(ServerPlayer player, Collection<Port> opened) {
      return this;
    }

    default boolean independent() {
      return !network();
    }

    default boolean network() {
      return false;
    }

    default Object identity() {
      return block();
    }

    default boolean removed(ServerPlayer p) {
      return block() != null && (block().isRemoved() || block().getLevel() != p.level());
    }

    default boolean valid(ServerPlayer p) {
      var be = block();
      if (be == null || removed(p)) return false;
      var pos = be.getBlockPos();
      return pos.closerToCenterThan(p.position(), 8)
          && p.level().hasChunkAt(pos)
          && p.level().getBlockEntity(pos) == be;
    }

    void read(Sink sink);
  }

  record Box(BaseContainerBlockEntity block) implements Port {
    public boolean valid(ServerPlayer p) {
      return StockServer.accessible(p, block);
    }

    public String name() {
      return block instanceof BarrelBlockEntity
          ? "Бочка"
          : block instanceof ShulkerBoxBlockEntity ? "Шалкеровый ящик" : "Сундук";
    }

    public void read(Sink sink) {
      for (int i = 0; i < block.getContainerSize() && sink.room(); i++) {
        var s = block.getItem(i);
        sink.item(s, s.getCount());
      }
    }
  }

  static List<Port> resolve(
      ServerPlayer player, StockServer.Session s, AbstractContainerMenu menu) {
    if (!StockServer.allowed(player) || !menu.stillValid(player)) return List.of();
    try {
      var boxes = StockServer.resolve(player, s, menu);
      if (!boxes.isEmpty()) return boxes.stream().<Port>map(Box::new).toList();
      String cl = menu.getClass().getName();
      Port port = null;
      if (cl.startsWith("appeng.")) port = GridPort.resolve(menu);
      if (cl.startsWith("net.p3pp3rf1y.sophisticated")) port = SophPort.resolve(menu, player);
      if (cl.startsWith("com.hrznstudio.titanium.")
          && net.neoforged.fml.ModList.get().isLoaded("functionalstorage"))
        port = DrawerPort.resolve(menu);
      if (port != null && port.valid(player)) return List.of(port);
      if (!menu.slots.isEmpty()
          && menu.getSlot(0).container instanceof BaseContainerBlockEntity be
          && be.getBlockPos().equals(s.click)
          && player.tickCount - s.clickTick <= 5
          && StockServer.accessible(player, be)
          && menu.slots.stream()
                  .filter(slot -> slot.container == be)
                  .map(slot -> slot.getContainerSlot())
                  .distinct()
                  .count()
              == be.getContainerSize()
          && menu.slots.stream()
              .filter(slot -> slot.container == be)
              .allMatch(slot -> slot.mayPickup(player))
          && (menu instanceof ChestMenu || cl.startsWith("com.buuz135.functionalstorage.")))
        return List.of(new Box(be));
    } catch (RuntimeException | LinkageError ex) {
      StockServer.problem(ex);
    }
    return List.of();
  }
}
