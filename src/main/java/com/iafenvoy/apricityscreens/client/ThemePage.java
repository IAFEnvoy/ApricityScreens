package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.api.CustomScreens;
import com.iafenvoy.apricityscreens.api.ScreenStyles;
import com.iafenvoy.apricityscreens.render.page.PageEffects;
import com.iafenvoy.apricityscreens.render.page.PageMedia;
import com.iafenvoy.apricityscreens.resource.PageCompiler;
import com.iafenvoy.apricityscreens.resource.ScreenRule.Mode;
import com.iafenvoy.apricityscreens.resource.Theme;
import com.iafenvoy.apricityscreens.screen.widget.ContainerLayer;
import com.iafenvoy.apricityscreens.screen.widget.NativeControls;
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
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

final class ThemePage implements AutoCloseable {
    private final Document document;
    private final Theme theme;
    private final PageVisit visit;
    private final Map<String, String> vars;
    private final long loadMicros;
    private PageRuntime runtime;
    private PageMedia media;
    private PageEffects effects;
    private String composition = "";
    PageInput input;
    private Screen owner;
    private boolean closed;
    private ContainerLayer containerLayer;
    private final NativeControls controls;
    private int width, height;
    private boolean waitingForScreen;
    private Identifier loadingBackground;
    private long deadline;
    private boolean readyLastFrame;

    ThemePage(Theme theme) {
        this(theme, null);
    }

    ThemePage(Theme theme, Screen screen) {
        long start = System.nanoTime();
        this.theme = theme;
        this.visit = screen == null || theme.rule().mode() == Mode.PANORAMA ? null : PageVisit.of(screen);
        this.vars = this.visit == null ? new HashMap<>() : this.visit.variables;
        this.vars.put("language", Minecraft.getInstance().getLanguageManager().getSelected());
        String html = this.compile(theme, screen, summary -> this.composition = summary);
        if (ApricityScreens.DEVELOPER.get()) {
            try {
                PageDiagnostics.validate(html);
            } catch (RuntimeException failure) {
                ApricityScreens.LOGGER.warn("Page {}: {}", theme.id(), failure.getMessage());
            }
        }
        HTML.putTemple(theme.path(), html);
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
            if (screen instanceof ResourceScreen p) {
                if (!p.definition.open().isEmpty()) this.document.body.setAttribute("data-open", p.definition.open());
                if (!p.definition.close().isEmpty())
                    this.document.body.setAttribute("data-close", p.definition.close());
            }
            if (ApricityScreens.REDUCE_MOTION.get()) {
                for (Element element : this.document.getElements()) {
                    element.setInlineStyleProperty("animation", "none", "important");
                    element.setInlineStyleProperty("transition", "none", "important");
                }
            }
            this.loadMicros = (System.nanoTime() - start) / 1000;
        } catch (RuntimeException e) {
            this.close();
            throw e;
        }
    }

    Theme preview(ResourceManager manager) {
        String pack = this.owner instanceof ResourceScreen custom ? custom.definition.pack() :
                manager.getResource(this.theme.id()).orElseThrow().sourcePackId();
        Theme replacement = this.theme.reread(manager, pack);
        String html = this.compile(replacement, this.owner, ignored -> {
        });
        PageDiagnostics.validate(html);
        return replacement;
    }

    private String compile(Theme theme, Screen screen, Consumer<String> details) {
        String html = theme.rule().palette().map(id -> ScreenStyles.resolve(theme.html(), id)).orElse(theme.html());
        if (html.contains("{{language}}")) {
            String code = Minecraft.getInstance().getLanguageManager().getSelected();
            Map<String, String> variants = theme.rule().languageVariants();
            String language = variants.getOrDefault(code, variants.getOrDefault("default", code));
            if (!language.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("Invalid language variant");
            html = html.replace("{{language}}", language);
        }
        return PageCompiler.compile(Minecraft.getInstance().getResourceManager(), theme.rule().page(),
                html.replace("{{variant}}", "default"), this.vars, screen, details);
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
        if (this.runtime != null && this.controls == null && this.owner != screen) {
            // Keep the panorama document and its animation clock, but release the old screen.
            this.dispose(this.runtime::close);
            this.runtime = null;
        }
        if (this.runtime == null) {
            this.owner = screen;
            Map<String, String> session = this.visit == null ? new HashMap<>() : this.visit.session;
            this.runtime = new PageRuntime(this.document, screen, this.theme.rule().page(), this.vars, session, CustomScreens.parent(screen), this::action);
            if (this.effects == null) this.effects = new PageEffects(this.document);
            if (this.controls != null) {
                this.controls.bind(this.runtime);
                this.input = new PageInput(this.document, this.runtime, this.vars, screen);
                this.input.bind(this.controls);
                this.media = new PageMedia(this.document);
                this.visit.mount(this.theme.rule().page());
            }
            if (this.controls != null) CustomScreens.notifyListeners(this.theme.rule().page(), true);
        }
        this.runtime.update();
        if (this.controls == null) this.effects.update(-1, -1);
    }

    private boolean action(String name, String value) {
        if (this.closed || this.owner != Minecraft.getInstance().screen || this.controls == null) return false;
        if (name.startsWith("scroll_")) return this.input.scroll(name, value);
        return switch (name) {
            case "open_screen" -> {
                String[] args = value.split(",", 33);
                Map<String, String> params = new HashMap<>();
                for (int i = 1; i < args.length; i++) {
                    int split = args[i].indexOf('=');
                    if (split <= 0) yield false;
                    params.put(args[i].substring(0, split).trim(), args[i].substring(split + 1));
                }
                yield CustomScreens.open(Identifier.parse(args[0].trim()), params);
            }
            case "back", "close" -> {
                if (this.owner instanceof ResourceScreen) yield CustomScreens.back();
                this.owner.onClose();
                yield Minecraft.getInstance().screen != this.owner;
            }
            case "root" -> CustomScreens.root();
            case "watch_refresh" ->
                    this.visit != null && this.visit.automaticRefreshAllowed(System.nanoTime()) && ScreenRouter.defer(() -> {
                        if (!this.closed && !ScreenRouter.refresh(this.owner, this)) this.runtime.rebuildRejected();
                    });
            case "refresh" -> value.isBlank() ? ScreenRouter.refresh(this.owner, this) : this.runtime.refresh(value);
            default -> false;
        };
    }

    boolean beginExit() {
        this.document.body.setAttribute("data-closing", "true");
        return true;
    }

    String debug(int x, int y) {
        StringBuilder path = new StringBuilder();
        for (Screen s = this.owner; s != null && path.length() < 512; s = CustomScreens.parent(s))
            path.append(s instanceof ResourceScreen p ? p.definition.theme().id() : s.getClass().getSimpleName()).append(" < ");
        String source = this.owner instanceof ResourceScreen p ? p.definition.pack() :
                Minecraft.getInstance().getResourceManager().getResource(this.theme.id()).map(Resource::sourcePackId).orElse("?");
        return this.theme.rule().page() + " @ " + source + " " + this.effects.debug() + " " + this.loadMicros + "us DOM " + this.document.getElements().size()
                + "\n" + path + "\n" + this.composition + "\n" + (this.input == null ? "" : this.input.debug(x, y)) + "\n" + (this.runtime == null ? "" : this.runtime.debug());
    }

    void draw(GuiGraphicsExtractor graphics, int x, int y) {
        if (this.input != null) this.input.update(x, y);
        if (this.controls != null) this.effects.update(x, y);
        ApricityGuiLayers.submitUi(graphics);
        if (this.media != null && this.runtime.modal() == null)
            this.media.draw(graphics, this.owner, x, y, this.input.hover);
        if (this.input != null) this.input.edges(graphics);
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
        this.close(true);
    }

    void close(boolean finish) {
        if (this.closed) return;
        this.closed = true;
        if (this.input != null) this.dispose(this.input::save);
        if (this.runtime != null) {
            if (!finish && this.visit != null) {
                Runnable detached = null;
                try {
                    detached = this.runtime.detachClose();
                } catch (RuntimeException invalid) {
                    ApricityScreens.LOGGER.warn("Invalid data-close in {}", this.theme.id());
                }
                this.visit.suspend(detached);
            }
            this.dispose(() -> this.runtime.close(finish));
        }
        if (this.effects != null) this.dispose(this.effects::close);
        if (this.controls != null) this.dispose(this.controls::close);
        if (this.containerLayer != null) this.dispose(this.containerLayer::close);
        this.dispose(this.document::remove);
        if (this.runtime != null && this.controls != null)
            CustomScreens.notifyListeners(this.theme.rule().page(), false);
    }

    private void dispose(Runnable cleanup) {
        try {
            cleanup.run();
        } catch (RuntimeException ex) {
            ApricityScreens.LOGGER.warn("Error closing {}", this.theme.id(), ex);
        }
    }
}
