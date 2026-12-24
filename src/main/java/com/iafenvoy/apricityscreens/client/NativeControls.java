package com.iafenvoy.apricityscreens.client;

import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.*;

/** Bind actual widgets rather than dispatching synthetic actions. */
final class NativeControls implements AutoCloseable {
    private record Original(int x, int y, int width, int height, boolean visible) {
        Original(AbstractWidget w) { this(w.getX(), w.getY(), w.getWidth(), w.getHeight(), w.visible); }
        void restore(AbstractWidget w) {
            w.setRectangle(width, height, x, y);
            w.visible = visible;
        }
    }

    private final Map<AbstractWidget, Original> original = new IdentityHashMap<>();
    private final Map<String, Element> actions = new LinkedHashMap<>();
    private final Document document;

    NativeControls(Document document) {
        this.document = document;
        for (var node : document.querySelectorAll("[data-action]")) {
            String key = node.getAttribute("data-action");
            if (actions.putIfAbsent(key, node) != null) throw new IllegalArgumentException("Duplicate control " + key);
        }
    }

    static String key(AbstractWidget widget) {
        if (widget instanceof EditBox) return "edit";
        if (widget instanceof ImageButton) return "image";
        return widget.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    void layout(Screen screen, boolean title, int mx, int my, int dx, int dy) {
        int bound = 0, index = 0;
        for (var child : screen.children()) {
            if (!(child instanceof AbstractWidget widget)) continue;
            int i = index++;
            var node = actions.get("#" + i);
            if (node == null) node = actions.get(key(widget));
            if (!title && node == null && dx == 0 && dy == 0 && !original.containsKey(widget)) continue;
            var saved = original.computeIfAbsent(widget, Original::new);
            if (title) widget.visible = node != null && saved.visible;
            if (node == null) {
                if (!title) widget.setPosition(saved.x + dx, saved.y + dy);
                continue;
            }
            var box = Bounds.read(document, node, screen);
            widget.setRectangle(box.width(), box.height(), box.x(), box.y());
            if (!title || !widget.visible) continue;
            var label = widget.getMessage().getString();
            if (!label.equals(node.getTextContent())) node.setTextContent(label);
            String color = !widget.active ? "#889598" : widget.isFocused() || widget.isMouseOver(mx, my) ? "#ffd88c" : "#f2faf6";
            if (!color.equals(node.getInlineStylePropertyValue("color"))) node.setInlineStyleProperty("color", color);
            if (widget.active) bound++;
        }
        if (title && bound == 0) throw new IllegalStateException("No usable native title actions");
    }

    @Override public void close() {
        original.forEach((widget, state) -> state.restore(widget));
        original.clear();
    }
}
