package com.iafenvoy.apricityscreens.screen.widget;

import com.iafenvoy.apricityscreens.mixin.SlotPositionAccessor;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.layout.Position;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Layout markers are passive. The same Slot objects drive vanilla rendering and hit testing.
 */
final class SlotLayout implements AutoCloseable {
    private record Marker(Element element, int start, int count, int columns, int pitchX, int pitchY) {
    }

    private record Point(int x, int y) {
        void apply(Slot slot) {
            SlotPositionAccessor access = (SlotPositionAccessor) slot;
            access.apricityScreens$setX(this.x);
            access.apricityScreens$setY(this.y);
        }
    }

    private final Document document;
    private final List<Slot> slots;
    private final List<Marker> markers = new ArrayList<>();
    private final Point[] original;
    private final boolean[] mapped;
    private final ContainerLayer.Skin[] skins;
    private final boolean customPanel;

    ContainerLayer.Skin skin(int index) {
        return this.skins[index];
    }

    private final boolean panelRelative;
    private long version = Long.MIN_VALUE;
    private long viewport = Long.MIN_VALUE;
    private int left, top;

    SlotLayout(Document document, AbstractContainerScreen<?> screen, ContainerLayer.Skin defaults) {
        this.document = document;
        this.slots = List.copyOf(screen.getMenu().slots);
        this.original = this.slots.stream().map(s -> new Point(s.x, s.y)).toArray(Point[]::new);
        this.mapped = new boolean[this.slots.size()];
        this.skins = new ContainerLayer.Skin[this.slots.size()];
        Arrays.fill(this.skins, defaults);
        this.customPanel = document.querySelector("[data-container]") != null;
        this.panelRelative = "panel".equals(document.body.getAttribute("data-slot-origin"));
        for (Element element : document.querySelectorAll("slot")) {
            // AUI recognizes <slot> itself. Only the native screen should paint the slot and stack.
            element.setAttribute("render-bg", "false");
            element.setAttribute("render-item", "false");
            element.setInlineStyleProperty("pointer-events", "none");
            this.add(new Marker(element, integer(element, "index", -1), 1, 1, 18, 18));
        }
        for (Element element : document.querySelectorAll("slot-grid"))
            this.add(new Marker(element, integer(element, "start", -1), integer(element, "count", -1),
                    integer(element, "columns", 9), integer(element, "pitch-x", 18), integer(element, "pitch-y", 18)));
    }

    private static int integer(Element e, String key, int fallback) {
        return e.hasAttribute(key) ? Integer.parseInt(e.getAttribute(key)) : fallback;
    }

    private void add(Marker marker) {
        if (marker.count < 1 || marker.start < 0 || marker.start > this.slots.size() - marker.count
                || marker.columns < 1 || marker.pitchX < 18 || marker.pitchY < 18
                || marker.pitchX > 4096 || marker.pitchY > 4096)
            throw new IllegalArgumentException("Invalid slot range or pitch starting at " + marker.start);
        ContainerLayer.Skin skin = this.skins[marker.start].override(marker.element);
        for (int i = marker.start; i < marker.start + marker.count; ++i) {
            if (this.mapped[i]) throw new IllegalArgumentException("Duplicate slot " + i);
            this.mapped[i] = true;
            this.skins[i] = skin;
        }
        this.markers.add(marker);
    }

    void apply(AbstractContainerScreen<?> screen) {
        // A mod may rebuild its menu on a tab switch. Never reuse markers or skins across slot sets.
        List<Slot> currentSlots = screen.getMenu().slots;
        if (currentSlots.size() != this.slots.size()) throw new IllegalStateException("Menu slot count changed");
        for (int i = 0; i < currentSlots.size(); i++) {
            Slot slot = currentSlots.get(i);
            if (slot != this.slots.get(i) || slot.index != i)
                throw new IllegalStateException("Menu slot identity changed at " + i);
        }
        if (this.markers.isEmpty() && !this.customPanel) return;
        long current = this.document.getVisualVersion();
        if (this.version == current && this.viewport == this.document.getViewportVersion() && this.left == screen.getLeftPos() && this.top == screen.getTopPos())
            return;
        this.left = screen.getLeftPos();
        this.top = screen.getTopPos();
        Point[] points = this.original.clone();
        for (Marker marker : this.markers) {
            Element.DOMRect box = marker.element.getBoundingClientRect();
            Position position = this.document.documentToGuiPosition(new Position(box.left, box.top));
            if (!Double.isFinite(position.x) || !Double.isFinite(position.y) || box.width <= 0 || box.height <= 0)
                throw new IllegalArgumentException("Missing layout at slot " + marker.start);
            int x = Math.toIntExact(Math.round(position.x)) - (this.panelRelative ? 0 : this.left);
            int y = Math.toIntExact(Math.round(position.y)) - (this.panelRelative ? 0 : this.top);
            for (int n = 0; n < marker.count; n++) {
                points[marker.start + n] = new Point(x + n % marker.columns * marker.pitchX,
                        y + n / marker.columns * marker.pitchY);
            }
        }
        // Validate the complete arrangement, including untouched slots, before moving anything.
        for (int i = 0; i < points.length; i++) {
            if (!this.mapped[i] && (!this.customPanel || !this.slots.get(i).isActive())) continue;
            Point p = points[i];
            if (p.x < 0 || p.y < 0 || p.x > screen.getImageWidth() - 16 || p.y > screen.getImageHeight() - 16)
                throw new IllegalArgumentException("Slot " + i + " outside panel at " + p);
            if (!this.mapped[i]) continue;
            for (int j = 0; j < points.length; j++) {
                if (i == j || !this.slots.get(j).isActive()) continue;
                if (Math.abs(points[j].x - p.x) < 18 && Math.abs(points[j].y - p.y) < 18)
                    throw new IllegalArgumentException("Overlapping slots " + i + " and " + j);
            }
        }
        for (int i = 0; i < points.length; i++) if (this.mapped[i]) points[i].apply(this.slots.get(i));
        this.version = current;
        this.viewport = this.document.getViewportVersion();
    }

    @Override
    public void close() {
        for (int i = 0; i < this.slots.size(); i++) if (this.mapped[i]) this.original[i].apply(this.slots.get(i));
    }
}
