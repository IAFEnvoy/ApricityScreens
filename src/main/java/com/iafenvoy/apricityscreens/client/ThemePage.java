package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.resource.Theme;
import com.sighs.apricityui.client.gui.ApricityGuiLayers;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.parser.HTML;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.HashMap;
import java.util.Map;

final class ThemePage implements AutoCloseable {
    private final Document document;
    private final Map<Element, Identifier> fields = new HashMap<>();
    private ContainerLayer containerLayer;
    private final NativeControls controls;
    private int width, height;
    private long nextUpdate;

    ThemePage(Theme theme) {
        HTML.putTemple(theme.path(), theme.html());
        document = Document.create(theme.path());
        if (document == null) throw new IllegalStateException("AUI rejected page");
        try {
            if (document.body == null || document.interceptsMouseEvents()) throw new IllegalStateException("Invalid page");
            controls = new NativeControls(document);
            for (var element : document.querySelectorAll("[data-bind]"))
                fields.put(element, Identifier.parse(element.getAttribute("data-bind")));
        } catch (RuntimeException e) {
            close();
            throw e;
        }
    }

    void draw(Screen screen, GuiGraphicsExtractor graphics) {
        if (!document.isActive()) throw new IllegalStateException("AUI document expired");
        if (screen.width != width || screen.height != height) {
            width = screen.width;
            height = screen.height;
            document.applyViewport(true);
        }
        long now = System.nanoTime();
        if (now - nextUpdate >= 0) {
            nextUpdate = now + 100_000_000L;
            fields.forEach((element, id) -> {
                String value = ScreenBindings.read(id, screen);
                if (!value.equals(element.getTextContent())) element.setTextContent(value);
            });
        }
        ApricityGuiLayers.submitUi(graphics);
    }

    ContainerLayer layer() { return containerLayer; }

    void layout(AbstractContainerScreen<?> container) {
        if (containerLayer == null) containerLayer = new ContainerLayer(document, container);
        containerLayer.update(controls);
    }

    void widgets(Screen screen, boolean title, int mouseX, int mouseY) {
        controls.layout(screen, title, mouseX, mouseY, 0, 0);
    }

    @Override public void close() {
        if (controls != null) controls.close();
        if (containerLayer != null) containerLayer.close();
        document.remove();
    }
}
