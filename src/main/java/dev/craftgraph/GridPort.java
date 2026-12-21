package dev.craftgraph;

import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.stacks.*;
import appeng.api.storage.IStorageProvider;
import appeng.me.cells.BasicCellInventory;
import appeng.menu.me.common.MEStorageMenu;
import appeng.parts.reporting.AbstractTerminalPart;
import appeng.parts.storagebus.StorageBusPart;
import java.util.Collection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;

record GridPort(AbstractTerminalPart part, BlockEntity block, Object grid, KeyCounter verified)
    implements Store.Port {
  static Store.Port resolve(AbstractContainerMenu menu) {
    if (menu instanceof MEStorageMenu me
        && me.getHost() instanceof AbstractTerminalPart part
        && part.getGridNode() != null
        && part.getGridNode().isActive())
      return new GridPort(part, part.getBlockEntity(), part.getGridNode().getGrid(), null);
    return null;
  }

  public String name() {
    return "МЭ-терминал";
  }

  public boolean network() {
    return true;
  }

  public Object identity() {
    return grid;
  }

  public boolean valid(ServerPlayer p) {
    if (!Store.Port.super.valid(p) || part.getHost().getPart(part.getSide()) != part) return false;
    var node = part.getGridNode();
    if (node == null
        || !node.isActive()
        || node.getGrid() != grid
        || !part.getLinkStatus().connected()) return false;
    return part.getViewCellStorage().isEmpty()
        && part.getClass().getName().startsWith("appeng.parts.reporting.")
        && part.getInventory() instanceof appeng.api.storage.SupplierStorage;
  }

  public boolean independent() {
    return verified != null;
  }

  // Only reconcile accounts from native cells and already opened standalone drawers.
  // Never query unknown blocks behind a storage bus.
  public Store.Port prepare(ServerPlayer player, Collection<Store.Port> opened) {
    var g = part.getGridNode().getGrid();
    var cached = g.getStorageService().getCachedInventory();
    if (cached.size() > 2200) return this;
    var cells = new KeyCounter();
    var external = new KeyCounter();
    int nodes = 0, slots = 0, buses = 0;
    for (var node : g.getNodes()) {
      if (++nodes > 2048) return this;
      var provider = node.getService(IStorageProvider.class);
      if (provider == null) continue;
      if (!node.isActive()) return this;
      if (provider instanceof StorageBusPart bus) {
        if (++buses > 32) return this;
        var host = bus.getBlockEntity();
        var target = host.getBlockPos().relative(bus.getSide());
        if (opened.stream()
            .noneMatch(
                p ->
                    p.standaloneDrawer()
                        && p.block().getLevel() == host.getLevel()
                        && p.block().getBlockPos().equals(target)
                        && p.valid(player))) return this;
        var mounted = bus.getInternalHandler();
        if (mounted == null) return this;
        mounted.getAvailableStacks(external);
        if (external.size() > 2200) return this;
        continue;
      }
      if (!(provider instanceof IChestOrDrive drive)) return this;
      for (int i = 0; i < drive.getCellCount(); i++) {
        if (++slots > 512) return this;
        var cell = drive.getOriginalCellInventory(i);
        if (cell == null) continue;
        if (cell.getClass() != BasicCellInventory.class) return this;
        cell.getAvailableStacks(cells);
        if (cells.size() > 2200) return this;
      }
    }
    external.addAll(cells);
    for (var entry : cached) if (entry.getLongValue() != external.get(entry.getKey())) return this;
    for (var entry : external) if (entry.getLongValue() != cached.get(entry.getKey())) return this;
    return new GridPort(part, block, grid, cells);
  }

  public void read(Store.Sink sink) {
    var cache =
        verified != null
            ? verified
            : part.getGridNode().getGrid().getStorageService().getCachedInventory();
    for (var entry : cache) {
      if (!sink.room()) break;
      long n = entry.getLongValue();
      if (n <= 0) continue;
      if (entry.getKey() instanceof AEItemKey it) sink.item(it.toStack(), n);
      else if (entry.getKey() instanceof AEFluidKey f) sink.fluid(f.toStack(1), n);
    }
  }
}
