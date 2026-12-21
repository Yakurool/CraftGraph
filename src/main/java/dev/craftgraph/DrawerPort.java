package dev.craftgraph;

import com.hrznstudio.titanium.container.BasicAddonContainer;
import java.lang.reflect.Method;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/** Keep the optional drawer dependency out of the compile class path. */
record DrawerPort(BlockEntity block, boolean fluid, Method creative, Method handler)
    implements Store.Port {
  static Store.Port resolve(AbstractContainerMenu menu) {
    if (!(menu instanceof BasicAddonContainer container)
        || !(container.getObject() instanceof BlockEntity d)) return null;
    String pkg = "com.buuz135.functionalstorage.block.tile.";
    try {
      boolean fluid = Class.forName(pkg + "FluidDrawerTile").isInstance(d);
      if (!fluid && !Class.forName(pkg + "DrawerTile").isInstance(d)) return null;
      return new DrawerPort(
          d,
          fluid,
          d.getClass().getMethod("isCreative"),
          d.getClass().getMethod(fluid ? "getFluidHandler" : "getStorage"));
    } catch (ReflectiveOperationException ex) {
      return null;
    }
  }

  public boolean standaloneDrawer() {
    return true;
  }

  public boolean valid(ServerPlayer p) {
    try {
      return Store.Port.super.valid(p) && Boolean.FALSE.equals(creative.invoke(block));
    } catch (ReflectiveOperationException ex) {
      return false;
    }
  }

  public String name() {
    return fluid ? "Ящик для жидкости" : "Ящик для предметов";
  }

  public void read(Store.Sink sink) {
    try {
      Object storage = handler.invoke(block);
      if (fluid) sink.tanks((IFluidHandler) storage);
      else {
        var h = (IItemHandler) storage;
        for (int i = 0; i < h.getSlots() && sink.room(); i++) {
          var it = h.getStackInSlot(i);
          sink.item(it, it.getCount());
        }
      }
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
  }
}
