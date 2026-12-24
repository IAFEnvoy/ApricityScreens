package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = ApricityScreens.MOD_ID, value = Dist.CLIENT)
public final class ScreenInspector {
    private static boolean enabled;

    private static boolean available() {
        return ApricityScreens.ENABLED.get() && !Boolean.getBoolean("apricity_screens.disabled") && Minecraft.getInstance().getOverlay() == null;
    }

    @SubscribeEvent
    public static void key(ScreenEvent.KeyPressed.Pre event) {
        if (event.getKeyCode() != GLFW.GLFW_KEY_F8 || !available()) return;
        enabled = !enabled;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void post(ScreenEvent.Render.Post event) {
        draw(event);
    }

    static void draw(ScreenEvent.Render event) {
        if (!enabled || !available()) return;
        Screen screen = event.getScreen();
        GuiGraphicsExtractor g = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int mx = event.getMouseX(), my = event.getMouseY();
        String detail = "GUI " + mx + "," + my;
        g.nextStratum();
        if (screen instanceof AbstractContainerScreen<?> c) {
            g.outline(c.getLeftPos(), c.getTopPos(), c.getImageWidth(), c.getImageHeight(), 0xff55ffcc);
            for (Slot slot : c.getMenu().slots) {
                if (!slot.isActive()) continue;
                int x = c.getLeftPos() + slot.x, y = c.getTopPos() + slot.y;
                g.outline(x, y, 16, 16, 0xffffc63d);
                g.fill(x, y, x + 15, y + 10, 0xcf161921);
                g.text(font, Integer.toString(slot.index), x + 1, y + 1, 0xffffda61, false);
                if (mx >= x && mx < x + 16 && my >= y && my < y + 16)
                    detail = "Slot " + slot.index + "  panel " + slot.x + "," + slot.y + "  GUI " + x + "," + y;
            }
        }
        int i = 0;
        for (GuiEventListener child : screen.children())
            if (child instanceof AbstractWidget w) {
                int index = i++;
                if (!w.visible) continue;
                g.outline(w.getX(), w.getY(), w.getWidth(), w.getHeight(), 0xff62c6ff);
                g.text(font, "#" + index, w.getX(), w.getY(), 0xff62c6ff);
                if (w.isMouseOver(mx, my))
                    detail = "#" + index + " " + NativeControls.key(w) + " " + w.getX() + "," + w.getY() + "  " + w.getWidth() + "x" + w.getHeight();
            }
        int y = my < 35 ? screen.height - 34 : 0;
        g.fill(0, y, screen.width, y + 34, 0xec091720);
        g.text(font, "F8 | " + screen.getClass().getName(), 3, y + 2, 0xffffffff);
        g.text(font, ScreenRouter.activeAdapter().map(id -> id + " | ").orElse("") + ScreenRouter.activeRule().map(Object::toString).orElse("native"), 3, y + 13, 0xff82f1d8);
        g.text(font, detail, 3, y + 24, 0xffffd86f);
    }
}
