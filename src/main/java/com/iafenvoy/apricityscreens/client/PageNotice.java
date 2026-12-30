package com.iafenvoy.apricityscreens.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * A single source-labelled notification channel, shared across page transitions.
 */
final class PageNotice {
    private static final SystemToast.SystemToastId TOKEN = new SystemToast.SystemToastId(3000L);
    private static long last;

    private PageNotice() {
    }

    static boolean show(Identifier page, String text) {
        long now = System.nanoTime();
        if (text.isBlank() || text.length() > 120 || text.chars().anyMatch(Character::isISOControl)
                || last != 0 && now - last < 1_000_000_000L) return false;
        last = now;
        SystemToast.addOrUpdate(Minecraft.getInstance().getToastManager(), TOKEN,
                Component.literal(page.toString()), Component.literal(text));
        return true;
    }
}
