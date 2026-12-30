package com.iafenvoy.apricityscreens.runtime.value;

import com.iafenvoy.apricityscreens.screen.widget.NativeControls;
import com.sighs.apricityui.behavior.ScrollModel;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.layout.Position;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Read-only queries scoped to one mounted page.
 */
record PageQueries(Document doc, Screen screen, Predicate<Element> enabled) {
    String read(String key) {
        if (key.startsWith("mouse:")) {
            Position pos = this.doc.documentToGuiPosition(this.doc.getMouseDocumentPosition());
            return switch (key) {
                case "mouse:x" -> Long.toString(Math.round(pos.x));
                case "mouse:y" -> Long.toString(Math.round(pos.y));
                default -> null;
            };
        }
        if (key.startsWith("hover:")) {
            Element target = this.doc.hitTest(this.doc.getMouseDocumentPosition());
            if (key.equals("hover:*"))
                return bool(target != null && target != this.doc.body && target != this.doc.getDocumentElement());
            if (key.equals("hover:button")) {
                for (Element e = target; e != null; e = e.parentElement)
                    if (e.hasAttribute("data-click") || e.hasAttribute("data-action") || "button".equalsIgnoreCase(e.tagName))
                        return "true";
                for (GuiEventListener child : this.screen.children())
                    if (child instanceof AbstractWidget w && w.visible && w.isHovered()) return "true";
                return "false";
            }
            Element e = this.doc.getElementById(key.substring(6));
            return bool(e != null && target != null && (target == e || e.contains(target)));
        }
        if (key.startsWith("focus:")) {
            Element e = this.doc.getElementById(key.substring(6));
            return bool(e != null && e == this.doc.getFocusedElement());
        }
        if (key.startsWith("enabled:")) {
            Element e = this.doc.getElementById(key.substring(8));
            return bool(e != null && !e.isDisabled() && this.enabled.test(e));
        }
        if (key.startsWith("input:")) {
            Element e = this.doc.getElementById(key.substring(6));
            if (e == null || "password".equalsIgnoreCase(e.getAttribute("type"))) return "";
            return switch (e.tagName.toLowerCase(Locale.ROOT)) {
                case "input", "textarea", "select" -> Objects.toString(e.getValue(), "");
                default -> "";
            };
        }
        if (key.startsWith("native:")) return this.nativeValue(key);
        if (!key.startsWith("element:")) return null;
        int split = key.indexOf('/');
        if (split < 0) return "";
        Element target = this.doc.getElementById(key.substring(split + 1));
        if (target == null) return "";
        Element.DOMRect box = target.getBoundingClientRect();
        return switch (key.substring(8, split)) {
            case "x" -> Double.toString(box.left);
            case "y" -> Double.toString(box.top);
            case "width" -> Double.toString(box.width);
            case "height" -> Double.toString(box.height);
            case "scroll_x" -> Double.toString(target.getScrollLeft());
            case "scroll_y" -> Double.toString(target.getScrollTop());
            case "percent_x" -> percent(target.getScrollLeft(), ScrollModel.scrollLimit(target, true));
            case "percent_y" -> percent(target.getScrollTop(), ScrollModel.scrollLimit(target, false));
            case "content_width" -> Double.toString(target.scrollWidth);
            case "content_height" -> Double.toString(target.scrollHeight);
            default -> "";
        };
    }

    private static String percent(double position, double maximum) {
        return Long.toString(maximum <= 0 ? 0 : Math.clamp(Math.round(position * 100 / maximum), 0, 100));
    }

    private String nativeValue(String key) {
        int split = key.indexOf('/');
        if (split < 0) return "";
        String locator = key.substring(split + 1);
        int i = 0, occurrence = 0;
        int suffix = locator.lastIndexOf('@');
        String lookup = suffix > 0 ? locator.substring(0, suffix) : locator;
        for (GuiEventListener child : this.screen.children()) {
            if (!(child instanceof AbstractWidget w)) continue;
            if (!locator.equals("#" + i++)) {
                if (!lookup.equals(NativeControls.key(w))) continue;
                if (suffix > 0 && !locator.equals(lookup + "@" + ++occurrence)) continue;
            }
            return switch (key.substring(7, split)) {
                case "active" -> bool(w.visible && w.active);
                case "label" -> w.getMessage().getString();
                case "focus" -> bool(w.isFocused());
                case "hover" -> bool(w.visible && w.isHovered());
                default -> "";
            };
        }
        return "";
    }

    private static String bool(boolean value) {
        return Boolean.toString(value);
    }
}
