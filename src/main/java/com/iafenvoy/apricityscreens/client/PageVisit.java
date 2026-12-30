package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.api.CustomScreens;
import com.iafenvoy.apricityscreens.api.CustomScreens.Phase;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Client-thread visit state. A suspended visit never owns a Screen or document.
 */
final class PageVisit {
    private static final ArrayDeque<PageVisit> stack = new ArrayDeque<>();
    final Map<String, String> variables;
    final Map<String, String> session;
    final Map<String, String> inputs = new HashMap<>();
    final Map<String, double[]> offsets = new HashMap<>();
    String focusedId;
    private int width, height;
    private long refreshWindow;
    private int automaticRefreshes;
    private final WeakReference<Screen> screen;
    private Identifier page;
    private Runnable exit;

    private PageVisit(Screen screen) {
        this.screen = new WeakReference<>(screen);
        this.variables = screen instanceof ResourceScreen custom ? custom.variables : new HashMap<>();
        this.session = screen instanceof ResourceScreen custom ? custom.session : new HashMap<>();
    }

    static void returnedToRoot(Screen screen) {
        if (!stack.isEmpty() && stack.peek().screen.get() != screen) clear();
    }

    static void arrive(Screen screen) {
        for (PageVisit visit : stack) {
            if (visit.screen.get() == screen) {
                while (stack.peek() != visit) stack.pop().finish();
                return;
            }
        }
        if (screen instanceof TitleScreen) clear();
    }

    static PageVisit of(Screen screen) {
        arrive(screen);
        if (stack.isEmpty() || stack.peek().screen.get() != screen) {
            if (stack.size() >= 32) stack.removeLast().finish();
            stack.push(new PageVisit(screen));
        }
        return stack.peek();
    }

    static void leave(Screen screen) {
        if (!stack.isEmpty() && stack.peek().screen.get() == screen) stack.pop().finish();
    }

    static void clear() {
        while (!stack.isEmpty()) stack.pop().finish();
    }

    boolean resized(int width, int height) {
        if (width == this.width && height == this.height) return false;
        boolean hadViewport = this.width > 0 && this.height > 0;
        this.width = width;
        this.height = height;
        return hadViewport;
    }

    boolean automaticRefreshAllowed(long now) {
        if (this.refreshWindow == 0 || now - this.refreshWindow >= 1_000_000_000L) {
            this.refreshWindow = now;
            this.automaticRefreshes = 0;
        }
        return ++this.automaticRefreshes <= 8;
    }

    void mount(Identifier id) {
        boolean resumed = id.equals(this.page);
        this.page = id;
        this.exit = null;
        CustomScreens.notifyVisit(id, resumed ? Phase.RESUME : Phase.ENTER);
    }

    void suspend(Runnable close) {
        this.exit = close;
        if (this.page != null) CustomScreens.notifyVisit(this.page, Phase.SUSPEND);
    }

    private void finish() {
        if (this.exit != null) this.exit.run();
        if (this.page != null) CustomScreens.notifyVisit(this.page, Phase.EXIT);
        this.variables.remove("__mounted");
    }
}
