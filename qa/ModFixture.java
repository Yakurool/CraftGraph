package qa;
import appeng.api.parts.*;
import appeng.api.stacks.*;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.blockentity.storage.DriveBlockEntity;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity;
import net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper;

final class ModFixture {
 static Item get(String id){return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));}
 static void place(ServerLevel l,BlockPos pos,String id){
  var block=BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));if(block.defaultBlockState().isAir())throw new IllegalArgumentException(id);
  l.setBlockAndUpdate(pos,block.defaultBlockState());
 }
 static void run(ServerPlayer p,BlockPos base,String op){
  if(!p.isCreative())throw new IllegalStateException();
  var l=p.serverLevel();
  var cable=base.offset(0,1,-3);var power=cable.west();var drive=cable.east();
  var barrel=base.offset(-2,0,-2);var tank=base.offset(-3,0,-2);
  var box=cable.above();var reservoir=base.offset(2,0,-2);
  if(op.equals("drawers")){
    place(l,box,"functionalstorage:oak_2");
    place(l,reservoir,"functionalstorage:fluid_1");
    return;
  }
  if(op.equals("load")){
    var h=l.getCapability(Capabilities.ItemHandler.BLOCK,box,null);
    for(int i=0;i<5;i++)h.insertItem(0,new ItemStack(Items.GOLD_INGOT,64),false);
    h.insertItem(1,new ItemStack(Items.OAK_PLANKS,9),false);
    var f=l.getCapability(Capabilities.FluidHandler.BLOCK,reservoir,null);
    Smoke.log("DRAWER "+h.getStackInSlot(0).getCount()+" "+h.getStackInSlot(1).getCount()+" "+f.fill(new FluidStack(Fluids.WATER,5250),IFluidHandler.FluidAction.EXECUTE));
    return;
  }
  if(op.equals("box")||op.equals("liquid")){
    var b=op.equals("box")?box:reservoir;
    var hit=new BlockHitResult(Vec3.atCenterOf(b),Direction.UP,b,false);
    var result=p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
    Smoke.log("DRAWER OPEN "+op+" "+result+" "+p.containerMenu.getClass().getName());
    if(p.containerMenu instanceof com.hrznstudio.titanium.container.IObjectContainer menu)
      Smoke.log("BACKING "+menu.getObject().getClass().getName());
    return;
  }
  if(op.equals("bus")){
    var host=PartHelper.getOrPlacePartHost(l,cable,true,p);
    Smoke.log("BUS "+host.addPart((IPartItem<?>)get("ae2:storage_bus"),Direction.UP,p));
    return;
  }
  if(op.equals("inspect")){
    var g=PartHelper.getPart(l,cable,Direction.SOUTH).getGridNode().getGrid();
    for(var n:g.getNodes()){
      var a=n.getService(appeng.api.storage.IStorageProvider.class);
      if(a!=null)Smoke.log("PROVIDER "+n.getOwner().getClass().getName()+" "+a.getClass().getName());
    }
    Smoke.log("GRID GOLD "+g.getStorageService().getCachedInventory().get(AEItemKey.of(Items.GOLD_INGOT)));
    return;
  }
  if(op.equals("make")){
    place(l,barrel,"sophisticatedstorage:iron_barrel");
    place(l,tank,"sophisticatedstorage:iron_tank");
    place(l,drive,"ae2:drive");place(l,power,"ae2:creative_energy_cell");
    var host=PartHelper.getOrPlacePartHost(l,cable,true,p);
    if(host==null)throw new IllegalStateException("cable host");
    Smoke.log("Cable "+host.addPart((IPartItem<?>)get("ae2:fluix_glass_cable"),null,p));
    Smoke.log("Terminal "+host.addPart((IPartItem<?>)get("ae2:terminal"),Direction.SOUTH,p));
    var unit=(DriveBlockEntity)l.getBlockEntity(drive);
    unit.getInternalInventory().setItemDirect(0,new ItemStack(get("ae2:item_storage_cell_1k")));
    unit.getInternalInventory().setItemDirect(1,new ItemStack(get("ae2:fluid_storage_cell_1k")));
    return;
  }
  if(op.equals("fill")){
   var be=(StorageBlockEntity)l.getBlockEntity(barrel);
   be.getStorageWrapper().getInventoryHandler().setStackInSlot(0,new ItemStack(Items.REDSTONE,19));
   var h=l.getCapability(Capabilities.FluidHandler.BLOCK,tank,null);
   if(h!=null)Smoke.log("TANK "+h.fill(new FluidStack(Fluids.WATER,4250),IFluidHandler.FluidAction.EXECUTE));
   var term=PartHelper.getPart(l,cable,Direction.SOUTH);
   var store=term.getGridNode().getGrid().getStorageService().getInventory();
   var source=IActionSource.ofPlayer(p);
   Smoke.log("POWER "+term.getGridNode().isActive()+" ITEMS "+store.insert(AEItemKey.of(Items.OAK_PLANKS),237,Actionable.MODULATE,source)+" WATER "+store.insert(AEFluidKey.of(Fluids.WATER),12000L,Actionable.MODULATE,source));
   return;
  }
  if(op.equals("off")){l.removeBlock(power,false);return;}
  if(op.equals("on")){place(l,power,"ae2:creative_energy_cell");return;}
  if(op.equals("terminal")){
   var term=PartHelper.getPart(l,cable,Direction.SOUTH);
   Smoke.log("TERM active "+term.getGridNode().isActive()+" open "+term.onUseWithoutItem(p,Vec3.atCenterOf(cable)));return;
  }
  if(op.equals("givebag")){
    var bag=new ItemStack(get("sophisticatedbackpacks:backpack"));
    p.getInventory().setItem(p.getInventory().selected,bag);
    BackpackWrapper.fromStack(bag).getInventoryHandler().setStackInSlot(0,new ItemStack(Items.DIAMOND,7));
    p.inventoryMenu.broadcastChanges();
    return;
  }
  if(op.equals("bag")){
    var bag=p.getMainHandItem();
    if(!bag.is(get("sophisticatedbackpacks:backpack")))throw new IllegalStateException("missing backpack");
    Smoke.log("BAG "+p.gameMode.useItem(p,l,bag,InteractionHand.MAIN_HAND));return;
  }
  if(op.equals("unbag")){p.getInventory().setItem(p.getInventory().selected,ItemStack.EMPTY);return;}
  var pos=op.equals("tank")?tank:barrel;
  var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.SOUTH,pos,false);
  Smoke.log("MOD OPEN "+op+" "+p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit)+" "+p.containerMenu.getClass().getName());
 }
}
