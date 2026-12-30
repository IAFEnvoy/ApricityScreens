package com.iafenvoy.apricityscreens.screen.widget;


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
 * Binds actual widgets. Vanilla owns activation and can still disable a bound widget.
 */
public final class NativeControls implements AutoCloseable {
    private final Map<AbstractWidget, Original> original = new IdentityHashMap<>();
    private final Map<String, Element> actions = new LinkedHashMap<>();
    private final Map<Element, AbstractWidget> mapped = new IdentityHashMap<>();
    private final Map<String, Integer> occurrences = new LinkedHashMap<>();
    private final Document document;
    private Access runtime;
    private Screen owner;
    private GuiEventListener suspended;

    public NativeControls(Document document) {
        this.document = document;
        for (Element node : document.querySelectorAll("[data-action]")) {
            String key = node.getAttribute("data-action");
            if (this.actions.putIfAbsent(key, node) != null)
                throw new IllegalArgumentException("Duplicate control " + key);
        }
    }

    public static String key(AbstractWidget widget) {
        if (widget instanceof EditBox) return "edit";
        if (widget instanceof ImageButton) return "image";
        return widget.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    public void bind(Access runtime) {
        this.runtime = runtime;
    }

    public AbstractWidget widget(Element node) {
        return this.mapped.get(node);
    }

    public void layout(Screen screen, boolean title, int mx, int my, int dx, int dy) {
        this.owner = screen;
        boolean modal = this.runtime != null && this.runtime.modal() != null;
        if (modal && screen.getFocused() != null) {
            if (this.suspended == null) this.suspended = screen.getFocused();
            screen.setFocused(null);
            screen.setDragging(false);
        }
        this.mapped.clear();
        this.occurrences.clear();
        int bound = 0, index = 0;
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof AbstractWidget widget)) continue;
            Element node = this.actions.get("#" + index++);
            String translation = key(widget);
            int occurrence = this.occurrences.merge(translation, 1, Integer::sum);
            if (node == null) node = this.actions.get(translation + "@" + occurrence);
            if (node == null && occurrence == 1) node = this.actions.get(translation);
            if (!modal && !title && node == null && dx == 0 && dy == 0 && !this.original.containsKey(widget)) continue;
            Original state = this.original.computeIfAbsent(widget, Original::new);
            state.observe(widget);
            boolean shown = node == null ? !title : node.isConnected() && (this.runtime == null || this.runtime.visible(node));
            if (node != null) {
                this.mapped.put(node, widget);
                if (shown) {
                    Element.DOMRect box = node.getBoundingClientRect();
                    shown = box.width > 0 && box.height > 0;
                    for (Element parent = node.parentElement; shown && parent != null; parent = parent.parentElement) {
                        if (!parent.hasAttribute("data-scroll")) continue;
                        Element.DOMRect clip = parent.getBoundingClientRect();
                        shown = box.left >= clip.left && box.top >= clip.top
                                && box.right <= clip.right && box.bottom <= clip.bottom;
                    }
                    if (shown) state.place(widget, Bounds.read(this.document, node, screen));
                }
            } else if (!title) {
                state.move(widget, dx, dy);
            }
            boolean enabled = shown && !modal && (node == null || this.runtime == null || this.runtime.enabled(node));
            widget.visible = state.visibility.apply(widget.visible, shown && (!modal || title));
            widget.active = state.activity.apply(widget.active, enabled);
            if ((!widget.active || !widget.visible) && screen.getFocused() == widget) screen.setFocused(null);
            if (!title || node == null || !widget.visible) continue;
            String label = widget.getMessage().getString();
            if (!label.equals(node.getTextContent())) node.setTextContent(label);
            boolean selected = widget.isFocused() || widget.isMouseOver(mx, my);
            if (node.hasAttribute("data-native-state")) {
                String value = !widget.active ? "disabled" : selected ? "selected" : "normal";
                if (!value.equals(node.getAttribute("data-native-state")))
                    node.setAttribute("data-native-state", value);
            } else {
                String color = !widget.active ? "#889598" : selected ? "#ffd88c" : "#f2faf6";
                if (!color.equals(node.getInlineStylePropertyValue("color")))
                    node.setInlineStyleProperty("color", color);
            }
            if (widget.active) bound++;
        }
        this.original.entrySet().removeIf(entry -> {
            if (screen.children().contains(entry.getKey())) return false;
            entry.getValue().restore(entry.getKey());
            return true;
        });
        if (!modal) {
            this.resumeFocus();
            if (title && bound == 0) throw new IllegalStateException("No usable native title actions");
        }
    }

    private void resumeFocus() {
        if (this.suspended != null && this.owner.getFocused() == null && this.owner.children().contains(this.suspended)
                && (!(this.suspended instanceof AbstractWidget widget) || widget.active && widget.visible))
            this.owner.setFocused(this.suspended);
        this.suspended = null;
    }

    @Override
    public void close() {
        this.original.forEach((widget, state) -> state.restore(widget));
        this.resumeFocus();
        this.original.clear();
        this.mapped.clear();
    }

    /**
     * Page state needed when mapping native controls onto the document.
     */
    public interface Access {
        Element modal();

        boolean visible(Element element);

        boolean enabled(Element element);
    }

    private static final class Original {
        private final InputPolicy.Flag visibility, activity;
        private int x, y, width, height;
        private int lastX, lastY, lastWidth, lastHeight;

        Original(AbstractWidget widget) {
            this.visibility = new InputPolicy.Flag(widget.visible);
            this.activity = new InputPolicy.Flag(widget.active);
            this.x = this.lastX = widget.getX();
            this.y = this.lastY = widget.getY();
            this.width = this.lastWidth = widget.getWidth();
            this.height = this.lastHeight = widget.getHeight();
        }

        void observe(AbstractWidget widget) {
            if (widget.getX() != this.lastX) this.x = widget.getX();
            if (widget.getY() != this.lastY) this.y = widget.getY();
            if (widget.getWidth() != this.lastWidth) this.width = widget.getWidth();
            if (widget.getHeight() != this.lastHeight) this.height = widget.getHeight();
        }

        void place(AbstractWidget widget, Bounds bounds) {
            widget.setRectangle(bounds.width(), bounds.height(), bounds.x(), bounds.y());
            this.lastX = widget.getX();
            this.lastY = widget.getY();
            this.lastWidth = widget.getWidth();
            this.lastHeight = widget.getHeight();
        }

        void move(AbstractWidget widget, int dx, int dy) {
            widget.setPosition(this.x + dx, this.y + dy);
            this.lastX = widget.getX();
            this.lastY = widget.getY();
            this.lastWidth = widget.getWidth();
            this.lastHeight = widget.getHeight();
        }

        void restore(AbstractWidget widget) {
            this.observe(widget);
            widget.setRectangle(this.width, this.height, this.x, this.y);
            widget.visible = this.visibility.apply(widget.visible, true);
            widget.active = this.activity.apply(widget.active, true);
        }
    }
}
