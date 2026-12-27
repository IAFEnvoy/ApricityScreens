package com.iafenvoy.apricityscreens.client;

import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bind actual widgets rather than dispatching synthetic actions.
 */
final class NativeControls implements AutoCloseable {
    private record Original(int x, int y, int width, int height, boolean visible) {
        Original(AbstractWidget w) {
            this(w.getX(), w.getY(), w.getWidth(), w.getHeight(), w.visible);
        }

        void restore(AbstractWidget w) {
            w.setRectangle(this.width, this.height, this.x, this.y);
            w.visible = this.visible;
        }
    }

    private final Map<AbstractWidget, Original> original = new IdentityHashMap<>();
    private final Map<String, Element> actions = new LinkedHashMap<>();
    private final Document document;

    NativeControls(Document document) {
        this.document = document;
        for (Element node : document.querySelectorAll("[data-action]")) {
            String key = node.getAttribute("data-action");
            if (this.actions.putIfAbsent(key, node) != null)
                throw new IllegalArgumentException("Duplicate control " + key);
        }
    }

    static String key(AbstractWidget widget) {
        if (widget instanceof EditBox) return "edit";
        if (widget instanceof ImageButton) return "image";
        return widget.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    void layout(Screen screen, boolean title, int mx, int my, int dx, int dy) {
        int bound = 0, index = 0;
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof AbstractWidget widget)) continue;
            int i = index++;
            Element node = this.actions.get("#" + i);
            if (node == null) node = this.actions.get(key(widget));
            if (!title && node == null && dx == 0 && dy == 0 && !this.original.containsKey(widget)) continue;
            Original saved = this.original.computeIfAbsent(widget, Original::new);
            if (title) widget.visible = node != null && saved.visible;
            if (node == null) {
                if (!title) widget.setPosition(saved.x + dx, saved.y + dy);
                continue;
            }
            Bounds box = Bounds.read(this.document, node, screen);
            widget.setRectangle(box.width(), box.height(), box.x(), box.y());
            if (!title || !widget.visible) continue;
            String label = widget.getMessage().getString();
            if (!label.equals(node.getTextContent())) node.setTextContent(label);
            if (node.hasAttribute("data-native-state")) {
                String state = !widget.active ? "disabled" : widget.isFocused() || widget.isMouseOver(mx, my) ? "selected" : "normal";
                if (!state.equals(node.getAttribute("data-native-state"))) node.setAttribute("data-native-state", state);
                if (widget.active) bound++;
                continue;
            }
            String color = !widget.active ? "#889598" : widget.isFocused() || widget.isMouseOver(mx, my) ? "#ffd88c" : "#f2faf6";
            if (!color.equals(node.getInlineStylePropertyValue("color"))) node.setInlineStyleProperty("color", color);
            if (widget.active) bound++;
        }
        if (title && bound == 0) throw new IllegalStateException("No usable native title actions");
    }

    @Override
    public void close() {
        this.original.forEach((widget, state) -> state.restore(widget));
        this.original.clear();
    }
}
