package dev.craftgraph;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.common.gui.StorageContainerMenuBase;

record SophPort(BlockEntity block, IStorageWrapper wrapper) implements Store.Port {
  static Store.Port resolve(AbstractContainerMenu menu, ServerPlayer p) {
    if (!(menu instanceof StorageContainerMenuBase<?> storage)) return null;
    var w = storage.getStorageWrapper();
    if (w == null) return null;
    var pos = storage.getBlockPosition();
    if (pos.isEmpty()) {
      if (menu.getClass().getName().startsWith("net.p3pp3rf1y.sophisticatedbackpacks."))
        return BagPort.create(w);
      return null;
    }
    var be = p.level().hasChunkAt(pos.get()) ? p.level().getBlockEntity(pos.get()) : null;
    return be == null ? null : new SophPort(be, w);
  }

  public Object identity() {
    return wrapper.getContentsUuid().<Object>map(x -> x).orElse(wrapper.getInventoryHandler());
  }

  public boolean valid(ServerPlayer p) {
    if (!Store.Port.super.valid(p)) return false;
    try {
      return block.getClass().getMethod("getStorageWrapper").invoke(block) == wrapper;
    } catch (ReflectiveOperationException ex) {
      return false;
    }
  }

  public String name() {
    return block.getClass().getSimpleName().contains("Tank")
        ? "Резервуар"
        : "Хранилище Sophisticated";
  }

  public void read(Store.Sink sink) {
    readWrapper(wrapper, sink);
    if (wrapper.getFluidHandler().isEmpty())
      sink.tanks(
          block
              .getLevel()
              .getCapability(Capabilities.FluidHandler.BLOCK, block.getBlockPos(), null));
  }

  static void readWrapper(IStorageWrapper wrapper, Store.Sink sink) {
    var h = wrapper.getInventoryHandler();
    for (int i = 0; i < h.getSlots() && sink.room(); i++) {
      var it = h.getStackInSlot(i);
      sink.item(it, it.getCount());
    }
    wrapper.getFluidHandler().ifPresent(sink::tanks);
  }
}
