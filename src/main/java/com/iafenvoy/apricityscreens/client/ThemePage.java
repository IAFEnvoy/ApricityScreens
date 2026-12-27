package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.api.ScreenBindings;
import com.iafenvoy.apricityscreens.api.ScreenStyles;
import com.iafenvoy.apricityscreens.resource.ScreenRule.Mode;
import com.iafenvoy.apricityscreens.resource.Theme;
import com.sighs.apricityui.client.gui.ApricityGuiLayers;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.loader.Loader;
import com.sighs.apricityui.parser.HTML;
import com.sighs.apricityui.resource.async.image.ImageAsyncHandler;
import com.sighs.apricityui.resource.async.image.ImageHandle;
import net.minecraft.client.Minecraft;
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
    private boolean waitingForScreen;
    private Identifier loadingBackground;
    private long deadline;
    private boolean readyLastFrame;

    ThemePage(Theme theme) {
        String html = theme.rule().palette().map(id -> ScreenStyles.resolve(theme.html(), id)).orElse(theme.html());
        if (html.contains("{{language}}")) {
            String code = Minecraft.getInstance().getLanguageManager().getSelected();
            Map<String, String> variants = theme.rule().languageVariants();
            String language = variants.getOrDefault(code, variants.getOrDefault("default", code));
            if (!language.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("Invalid language variant");
            html = html.replace("{{language}}", language);
        }
        HTML.putTemple(theme.path(), html.replace("{{variant}}", "default"));
        this.document = Document.create(theme.path());
        if (this.document == null) throw new IllegalStateException("AUI rejected page");
        try {
            if (this.document.body == null || this.document.interceptsMouseEvents())
                throw new IllegalStateException("Invalid page");
            this.waitingForScreen = "false".equals(this.document.body.getAttribute("data-screen-ready"));
            String background = this.document.body.getAttribute("data-loading-background");
            if (this.waitingForScreen && background != null && !background.isBlank()) {
                this.loadingBackground = Identifier.parse(background);
                this.deadline = System.nanoTime() + 3_000_000_000L;
            }
            this.controls = theme.rule().mode() == Mode.PANORAMA ? null : new NativeControls(this.document);
            for (Element element : this.document.querySelectorAll("[data-bind]"))
                this.fields.put(element, Identifier.parse(element.getAttribute("data-bind")));
        } catch (RuntimeException e) {
            this.close();
            throw e;
        }
    }

    private boolean imagesReady() {
        boolean ready = true;
        for (Element image : this.document.querySelectorAll("img")) {
            String src = image.getAttribute("src");
            if (src == null || src.isBlank()) continue;
            ImageHandle handle = ImageAsyncHandler.INSTANCE.request(Loader.resolve(this.document.getPath(), src));
            if (handle != null && handle.texture() == null) ready = false;
        }
        return ready;
    }

    void prepare(Screen screen, ThemePage panorama) {
        if (!this.document.isActive()) throw new IllegalStateException("AUI document expired");
        if (screen.width != this.width || screen.height != this.height) {
            this.width = screen.width;
            this.height = screen.height;
            this.document.applyViewport(true);
            // applyViewport marks layout dirty; bounds are read before submitUi.
            this.document.commitRenderState();
        }
        if (this.loadingBackground != null) {
            boolean ready = this.imagesReady() & (panorama == null || panorama.imagesReady());
            // Allow the batched GUI layer to publish one complete frame before revealing it.
            if ((ready && this.readyLastFrame) || System.nanoTime() >= this.deadline)
                this.loadingBackground = null;
            this.readyLastFrame = ready;
        }
        // Start opt-in entrance transitions only after the loading overlay is gone.
        if (this.waitingForScreen && this.loadingBackground == null && Minecraft.getInstance().getOverlay() == null) {
            this.waitingForScreen = false;
            this.document.body.setAttribute("data-screen-ready", "true");
            this.document.flushPendingStyleUpdates();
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
        if (this.loadingBackground != null) {
            graphics.nextStratum();
            graphics.blit(this.loadingBackground, 0, 0, this.width, this.height, 0, 1, 0, 1);
        }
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
