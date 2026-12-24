package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.resource.Theme;
import com.sighs.apricityui.client.gui.ApricityGuiLayers;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.parser.HTML;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;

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
        this.document = Document.create(theme.path());
        if (this.document == null) throw new IllegalStateException("AUI rejected page");
        try {
            if (this.document.body == null || this.document.interceptsMouseEvents())
                throw new IllegalStateException("Invalid page");
            this.controls = new NativeControls(this.document);
            for (Element element : this.document.querySelectorAll("[data-bind]"))
                this.fields.put(element, Identifier.parse(element.getAttribute("data-bind")));
        } catch (RuntimeException e) {
            this.close();
            throw e;
        }
    }

    void prepare(Screen screen) {
        if (!this.document.isActive()) throw new IllegalStateException("AUI document expired");
        if (screen.width != this.width || screen.height != this.height) {
            this.width = screen.width;
            this.height = screen.height;
            this.document.applyViewport(true);
            // applyViewport marks layout dirty; bounds are read before submitUi.
            this.document.commitRenderState();
        }
        long now = System.nanoTime();
        if (now - this.nextUpdate >= 0) {
            this.nextUpdate = now + 100_000_000L;
            this.fields.forEach((element, id) -> {
                String value = ScreenBindings.read(id, screen);
                if (!value.equals(element.getTextContent())) element.setTextContent(value);
            });
        }
    }

    void draw(GuiGraphicsExtractor graphics) {
        ApricityGuiLayers.submitUi(graphics);
    }

    ContainerLayer layer() {
        return this.containerLayer;
    }

    void layout(AbstractContainerScreen<?> container) {
        if (this.containerLayer == null) this.containerLayer = new ContainerLayer(this.document, container);
        this.containerLayer.update(this.controls);
    }

    void widgets(Screen screen, boolean title, int mouseX, int mouseY) {
        this.controls.layout(screen, title, mouseX, mouseY, 0, 0);
    }

    @Override
    public void close() {
        if (this.controls != null) this.controls.close();
        if (this.containerLayer != null) this.containerLayer.close();
        this.document.remove();
    }
}
