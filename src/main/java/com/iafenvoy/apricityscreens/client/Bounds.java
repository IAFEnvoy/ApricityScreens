package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.mixin.PanelAccessor;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.layout.Position;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

record Bounds(int x, int y, int width, int height) {
    static Bounds panel(AbstractContainerScreen<?> c) {
        return new Bounds(c.getLeftPos(), c.getTopPos(), c.getImageWidth(), c.getImageHeight());
    }

    static Bounds read(Document document, Element element, Screen screen) {
        var box = element.getBoundingClientRect();
        var start = document.documentToGuiPosition(new Position(box.left, box.top));
        var end = document.documentToGuiPosition(new Position(box.right, box.bottom));
        if (!(start.x >= -0.5 && start.y >= -0.5 && end.x <= screen.width + 0.5 && end.y <= screen.height + 0.5))
            throw new IllegalArgumentException("Element outside viewport: " + start + " -> " + end);
        int x = (int)Math.round(start.x), y = (int)Math.round(start.y);
        int w = (int)Math.round(end.x) - x, h = (int)Math.round(end.y) - y;
        if (w < 1 || h < 1) throw new IllegalArgumentException("Empty element: " + start);
        return new Bounds(x, y, w, h);
    }

    void apply(AbstractContainerScreen<?> c) {
        var a = (PanelAccessor)c;
        a.apricityScreens$left(x);
        a.apricityScreens$top(y);
        a.apricityScreens$width(width);
        a.apricityScreens$height(height);
    }
}
