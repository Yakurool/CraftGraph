package dev.craftgraph;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.*;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;

record BagPort(IBackpackWrapper wrapper, UUID uuid) implements Store.Port {
  static Store.Port create(IStorageWrapper w) {
    return w instanceof IBackpackWrapper bag && bag.getContentsUuid().isPresent()
        ? new BagPort(bag, bag.getContentsUuid().get())
        : null;
  }

  public String id() {
    return "bag/" + uuid;
  }

  public String name() {
    return "Рюкзак";
  }

  public BlockEntity block() {
    return null;
  }

  public Object identity() {
    return uuid;
  }

  public boolean valid(ServerPlayer p) {
    return p.getInventory().items.stream().anyMatch(s -> !s.isEmpty() && s == wrapper.getBackpack())
        && wrapper.getContentsUuid().filter(uuid::equals).isPresent();
  }

  public boolean removed(ServerPlayer p) {
    return !valid(p);
  }

  public void read(Store.Sink sink) {
    SophPort.readWrapper(wrapper, sink);
  }
}
