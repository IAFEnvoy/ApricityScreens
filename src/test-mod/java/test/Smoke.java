package test;

import com.iafenvoy.apricityscreens.client.ScreenRouter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import com.iafenvoy.apricityscreens.ApricityScreens;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

@Mod("apricity_screens_test")
public class Smoke {
    private int stage, frames, sample;
    private record Sample(Block block, String name, int storage) {}
    private static final Sample[] CASES = {
            new Sample(Blocks.CHEST,"chest",27), new Sample(Blocks.BARREL,"barrel",27),
            new Sample(Blocks.SHULKER_BOX,"shulker_box",27), new Sample(Blocks.ANVIL,"anvil",3),
            new Sample(Blocks.BREWING_STAND,"brewing_stand",5), new Sample(Blocks.ENCHANTING_TABLE,"enchanting_table",2),
            new Sample(Blocks.SMOKER,"smoker",3), new Sample(Blocks.BLAST_FURNACE,"blast_furnace",3)
    };

    private void inspector(Minecraft mc) {
        require(NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Pre(mc.screen, new KeyEvent(297,0,0))).isCanceled());
    }

    private void jump(int value) { stage=value; frames=0; }

    private void prepare(Minecraft mc, Sample test) {
        server(mc, p -> {
            var world=p.level();
            world.setBlockAndUpdate(furnacePos.below(), Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(furnacePos.above(), Blocks.AIR.defaultBlockState());
            if (world.getBlockEntity(furnacePos) instanceof net.minecraft.world.Container old) old.clearContent();
            world.setBlockAndUpdate(furnacePos, test.block.defaultBlockState());
            p.setExperienceLevels(32);
            var item = switch (test.name) {
                case "brewing_stand" -> PotionContents.createItemStack(Items.POTION, Potions.WATER);
                case "enchanting_table", "anvil" -> new ItemStack(Items.DIAMOND_SWORD);
                case "smoker" -> new ItemStack(Items.BEEF);
                case "blast_furnace" -> new ItemStack(Items.RAW_IRON);
                default -> new ItemStack(Items.EMERALD, 3);
            };
            p.getInventory().setItem(9,item);
            p.getInventory().setItem(10,new ItemStack(switch(test.name) {
                case "brewing_stand" -> Items.BLAZE_POWDER;
                case "enchanting_table" -> Items.LAPIS_LAZULI;
                default -> Items.COAL;
            }, 3));
            p.getInventory().setItem(11,new ItemStack(Items.NETHER_WART));
            p.inventoryMenu.broadcastChanges();
        });
    }
    private net.minecraft.core.BlockPos furnacePos;
    private long start;
    private boolean done;
    private volatile boolean saved;
    private CompletableFuture<Void> task;

    public Smoke() {
        if (Boolean.getBoolean("screens.smoke")) NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, this::tick);
    }

    private void next() {
        System.out.println("SMOKE OK stage=" + stage + " rule=" + ScreenRouter.activeRule());
        stage++;
        frames = 0;
    }

    private void server(Minecraft mc, Consumer<ServerPlayer> work) {
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        task = server.submit(() -> work.accept(server.getPlayerList().getPlayer(id)));
    }

    private void capture(Minecraft mc, String target) {
        require(ScreenRouter.activeRule().orElseThrow().getPath().endsWith("/" + target + ".json"));
        saved = false;
        Screenshot.grab(mc.gameDirectory, target + ".png", mc.getMainRenderTarget(), 1, message -> saved = true);
        next();
    }

    private static void require(boolean ok) {
        if (!ok) throw new AssertionError("unexpected screen or slot state");
    }

    private static void click(Minecraft mc, int x, int y) {
        var screen = mc.screen;
        var mouse = new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0));
        require(screen.mouseClicked(mouse, false));
        if (screen == mc.screen) screen.mouseReleased(mouse);
    }

    private static void slot(Minecraft mc, int index) {
        var screen = (AbstractContainerScreen<?>) mc.screen;
        var slot = screen.getMenu().getSlot(index);
        click(mc, screen.getLeftPos() + slot.x + 8, screen.getTopPos() + slot.y + 8);
    }

    private void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (done) return;
        try {
            if (start == 0) start = System.currentTimeMillis();
            if (System.currentTimeMillis() - start > 175000 || frames > 580) throw new AssertionError("timeout");
            if (mc.getOverlay() != null) return;
            if (++frames % 100 == 0) System.out.println("WAIT " + stage + " " + mc.screen);
            if (frames < 5) return;
            if (task != null) {
                if (!task.isDone()) return;
                task.join();
                task = null;
            }
            switch (stage) {
                case 0 -> { if (!(mc.screen instanceof TitleScreen)) return;
                    if (frames == 12) ApricityScreens.ALLOW_FULL.set(false);
                    if (frames == 22) {
                        require(ScreenRouter.activeRule().isEmpty());
                        ApricityScreens.ALLOW_FULL.set(true);
                    }
                    if (frames > 50) capture(mc, "title"); }
                case 1 -> {
                    if (!saved) return;
                    var button = mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .filter(b -> b.getMessage().getString().equals(Component.translatable("menu.options").getString())).findFirst().orElseThrow();
                    require(button.visible && button.getX() > mc.screen.width / 2);
                    click(mc, button.getX()+5, button.getY()+5);
                    next();
                }
                case 2 -> {
                    require(mc.screen instanceof OptionsScreen && ScreenRouter.activeRule().isEmpty());
                    mc.screen.onClose();
                    next();
                }
                case 3 -> {
                    require(mc.screen instanceof TitleScreen && ScreenRouter.activeRule().isPresent());
                    mc.createWorldOpenFlows().createFreshLevel("UI-" + System.currentTimeMillis(), MinecraftServer.DEMO_SETTINGS,
                            WorldOptions.DEMO_OPTIONS, WorldPresets::createNormalWorldDimensions, mc.screen);
                    next();
                }
                case 4 -> {
                    if (mc.player == null || mc.screen != null) return;
                    server(mc, p -> {
                        p.setGameMode(GameType.SURVIVAL);
                        p.getInventory().setItem(9, new ItemStack(Items.RAW_IRON, 2));
                        p.getInventory().setItem(10, ItemStack.EMPTY);
                        p.getInventory().setItem(11, new ItemStack(Items.COAL, 1));
                        p.inventoryMenu.broadcastChanges();
                    });
                    next();
                }
                case 5 -> {
                    if (mc.player.getInventory().getItem(9).getCount() != 2) return;
                    mc.setScreen(new InventoryScreen(mc.player));
                    next();
                }
                case 6 -> {
                    var menu = mc.player.inventoryMenu;
                    if (frames == 12) {
                        require(menu.getSlot(9).y == 106);
                        ApricityScreens.ALLOW_FULL.set(false);
                    }
                    if (frames == 22) {
                        require(menu.getSlot(9).y == 84 && ScreenRouter.activeRule().isEmpty());
                        ApricityScreens.ALLOW_FULL.set(true);
                    }
                    if (frames == 32) {
                        var inv = (InventoryScreen) mc.screen;
                        click(mc, inv.getLeftPos()+130, inv.getTopPos()+60);
                    }
                    if (frames == 42) {
                        var inv = (InventoryScreen) mc.screen;
                        require(ScreenRouter.activeRule().isEmpty() && inv.getImageWidth()==176 && menu.getSlot(9).y==84);
                        click(mc, inv.getLeftPos()+110, inv.height/2-16);
                    }
                    if (frames < 55) return;
                    require(menu.getSlot(9).y == 106 && menu.getSlot(36).y == 84);
                    require(mc.screen instanceof InventoryScreen inv && inv.getImageWidth()==188 && inv.getImageHeight()==181);
                    capture(mc, "inventory");
                }
                case 7 -> {
                    if (!saved) return;
                    var inventory = (InventoryScreen) mc.screen;
                    click(mc, inventory.getLeftPos()+16, inventory.getTopPos()+114);
                    click(mc, inventory.getLeftPos()+34, inventory.getTopPos()+114);
                    require(mc.player.getInventory().getItem(10).getCount() == 2);
                    next();
                }
                case 8 -> {
                    if (furnacePos == null) {
                        mc.screen.onClose();
                        require(mc.player.inventoryMenu.getSlot(9).y == 84 && mc.player.inventoryMenu.getSlot(36).y == 142);
                        furnacePos = mc.player.blockPosition().east();
                        server(mc, p -> {
                            require(p.inventoryMenu.getSlot(9).y == 84);
                            require(p.getInventory().getItem(9).isEmpty() && p.getInventory().getItem(10).getCount() == 2);
                            p.level().setBlockAndUpdate(furnacePos, Blocks.FURNACE.defaultBlockState());
                        });
                        return;
                    }
                    if (!mc.level.getBlockState(furnacePos).is(Blocks.FURNACE)) return;
                    // Use the normal ordered connection after the inventory close packet.
                    var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(furnacePos),
                            net.minecraft.core.Direction.WEST, furnacePos, false);
                    mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                    next();
                }
                case 9 -> {
                    if (!(mc.screen instanceof FurnaceScreen f) || f.getMenu().getSlot(4).getItem().getCount() != 2) return;
                    require(f.getMenu().getSlot(0).x == 44 && f.getMenu().getSlot(2).x == 132);
                    slot(mc, 4); click(mc, f.getLeftPos()+52, f.getTopPos()+25);
                    slot(mc, 5); click(mc, f.getLeftPos()+52, f.getTopPos()+61);
                    next();
                }
                case 10 -> {
                    if (!(mc.screen instanceof FurnaceScreen f) || !f.getMenu().isLit() || f.getMenu().getBurnProgress() < .2f) return;
                    capture(mc, "furnace");
                }
                case 11 -> {
                    if (!saved || !(mc.screen instanceof FurnaceScreen f) || !f.getMenu().getSlot(2).getItem().is(Items.IRON_INGOT)) return;
                    click(mc, f.getLeftPos()+140, f.getTopPos()+43); slot(mc, 3);
                    next();
                }
                case 12 -> {
                    require(mc.player.getInventory().getItem(9).is(Items.IRON_INGOT));
                    server(mc, p -> require(p.containerMenu.getSlot(0).x == 56 && p.getInventory().getItem(9).is(Items.IRON_INGOT) && p.containerMenu.getCarried().isEmpty()));
                    next();
                }
                case 13 -> { mc.screen.onClose(); next(); }
                case 14 -> {
                    require(mc.screen == null && ScreenRouter.activeRule().isEmpty());
                    if (sample < CASES.length) {
                        prepare(mc, CASES[sample]);
                        next();
                        return;
                    }
                    System.out.println("CLIENT_SMOKE_PASS scenario=title_inventory_furnace_extended");
                    done = true;
                    mc.stop();
                }
                case 15 -> {
                    if (!mc.level.getBlockState(furnacePos).is(CASES[sample].block)) return;
                    var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(furnacePos),
                            net.minecraft.core.Direction.WEST, furnacePos, false);
                    mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                    next();
                }
                case 16 -> {
                    if (!(mc.screen instanceof AbstractContainerScreen<?> c) || frames < 12) return;
                    var test = CASES[sample];
                    System.out.println("TESTING " + test.name + " " + c.getClass());
                    require(ScreenRouter.activeRule().orElseThrow().getPath().endsWith("/"+test.name+".json"));
                    slot(mc, test.storage); slot(mc, 0);
                    if (sample == 3) {
                        var edit=(EditBox)c.children().stream().filter(EditBox.class::isInstance).findFirst().orElseThrow();
                        require(edit.getX() == c.getLeftPos()+49 && edit.getWidth()==119);
                        edit.setValue("Apricity");
                    }
                    if (sample >= 4) { slot(mc,test.storage+1); slot(mc,sample==4?4:1); }
                    if (sample == 4) { slot(mc,7); slot(mc,3); }
                    next();
                }
                case 17 -> {
                    if (frames < 12) return;
                    var c=(AbstractContainerScreen<?>)mc.screen;
                    if (c instanceof AnvilScreen a && !a.getMenu().getSlot(2).getItem().getHoverName().getString().equals("Apricity")) return;
                    if (c instanceof BrewingStandScreen b && b.getMenu().getBrewingTicks() <= 0) return;
                    if (c instanceof AbstractFurnaceScreen<?> f && !f.getMenu().isLit()) return;
                    if (c instanceof EnchantmentScreen e && e.getMenu().costs[0] == 0) return;
                    capture(mc, CASES[sample].name);
                }
                case 18 -> {
                    if (!saved) return;
                    if (sample == 0) inspector(mc);
                    if (sample == 5) {
                        var c=(EnchantmentScreen)mc.screen;
                        click(mc,c.getLeftPos()+64,c.getTopPos()+19);
                    }
                    next();
                }
                case 19 -> {
                    if (sample == 5 && !mc.player.containerMenu.getSlot(0).getItem().isEnchanted()) return;
                    server(mc, p -> {
                        var menu=p.containerMenu;
                        require(menu != p.inventoryMenu && menu.getCarried().isEmpty());
                        if (sample < 3) require(menu.getSlot(0).getItem().is(Items.EMERALD) && menu.getSlot(0).getItem().getCount()==3);
                        if (sample == 3) require(menu.getSlot(2).getItem().getHoverName().getString().equals("Apricity"));
                        if (sample == 4) require(((net.minecraft.world.inventory.BrewingStandMenu)menu).getBrewingTicks()>0);
                        if (sample == 5) require(menu.getSlot(0).getItem().isEnchanted());
                        if (sample >= 6) require(((net.minecraft.world.inventory.AbstractFurnaceMenu)menu).isLit());
                    });
                    if (sample == 0) {
                        saved=false;
                        Screenshot.grab(mc.gameDirectory,"inspector.png",mc.getMainRenderTarget(),1,message->saved=true);
                    }
                    next();
                }
                case 20 -> {
                    if (!saved) return;
                    if (sample == 0) inspector(mc);
                    mc.screen.onClose();
                    sample++;
                    jump(14);
                }
            }
        } catch (Throwable error) {
            System.out.println("CLIENT_SMOKE_FAIL stage=" + stage + " screen=" + mc.screen);
            error.printStackTrace();
            done = true;
            mc.stop();
        }
    }
}
