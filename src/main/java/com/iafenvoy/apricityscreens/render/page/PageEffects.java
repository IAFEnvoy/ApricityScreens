package com.iafenvoy.apricityscreens.render.page;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.screen.dom.ElementAttributes;
import com.sighs.apricityui.element.Img;
import com.sighs.apricityui.element.Texture;
import com.sighs.apricityui.init.Document;
import com.sighs.apricityui.init.Element;
import com.sighs.apricityui.layout.Position;
import com.sighs.apricityui.layout.Size;
import com.sighs.apricityui.style.Animation;
import com.sighs.apricityui.style.Cursor;
import com.sighs.apricityui.style.Transition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tracks only opt-in elements. AUI owns transitions, hit testing, cursor resources and texture caching.
 */
public final class PageEffects implements AutoCloseable {
    private final Document document;
    private final PageIcons icons = new PageIcons();
    private final List<Slideshow> slides = new ArrayList<>();
    private final List<Layer> layers = new ArrayList<>();
    private final boolean reduced = ApricityScreens.REDUCE_MOTION.get();
    private int previousX = Integer.MIN_VALUE, previousY = Integer.MIN_VALUE;

    public PageEffects(Document doc) {
        this.document = doc;
        int avatars = 0;
        for (Element element : List.copyOf(doc.getElements())) {
            cursor(element);
            if (element.hasAttribute("data-splashes")) {
                String[] texts = element.getAttribute("data-splashes").split("\\|", 64);
                if (texts.length > 0) element.setTextContent(texts[ThreadLocalRandom.current().nextInt(texts.length)]);
            }
            if ("player".equals(element.getAttribute("data-avatar")) && avatars++ < 32) avatar(element);
            if (element instanceof Texture && element.hasAttribute("data-mod-icon")) this.icons.add(element);
            if (element instanceof Img || element instanceof Texture) {
                String fallback = element.getAttribute("data-fallback");
                if (fallback != null && !fallback.isBlank()) {
                    if (element instanceof Img)
                        element.addEventListener("error", event -> element.setAttribute("src", fallback));
                    else fallback(element, fallback);
                }
                if (element.hasAttribute("data-slides") && this.slides.size() < 64)
                    this.slides.add(new Slideshow(element, this.reduced));
            }
            if (this.reduced) continue;
            if (element.hasAttribute("data-stagger")) {
                int step = Math.clamp((int) ElementAttributes.number(element, "data-stagger", 0), 0, 5000);
                int delay = 0;
                for (Element child : element.getChildren()) {
                    if (Animation.hasAnimationSpec(child.getComputedStyle()))
                        child.setInlineStyleProperty("animation", child.getComputedStyle().animation + " " + delay + "ms");
                    delay = Math.min(30000, delay + step);
                }
            }
            if (element.hasAttribute("data-parallax") && this.layers.size() < 64) {
                double amplitude = Math.clamp(ElementAttributes.number(element, "data-parallax", 0), -256, 256);
                String transform = element.getComputedStyle().transform;
                this.layers.add(new Layer(element, amplitude, transform == null || transform.equals("none") ? "" : " " + transform));
            }
        }
    }

    private static void cursor(Element element) {
        String value = element.getComputedStyle().cursor;
        if (value != null && !value.isBlank() && !value.equals("auto") && !value.equals("unset")) return;
        if (element.hasAttribute("data-click") || element.hasAttribute("data-action") ||
                "button".equalsIgnoreCase(element.tagName) || element.hasAttribute("data-draggable")) {
            element.setInlineStyleProperty("cursor", "pointer");
            element.setInlineStyleProperty("user-select", "none");
        }
    }

    private static void avatar(Element target) {
        Minecraft mc = Minecraft.getInstance();
        Identifier skin = mc.player == null ? DefaultPlayerSkin.get(mc.getUser().getProfileId()).body().texturePath()
                : mc.player.getSkin().body().texturePath();
        if ("static".equals(target.getComputedStyle().position)) target.setInlineStyleProperty("position", "relative");
        target.setInlineStyleProperty("overflow", "hidden");
        // 8x8 head and hat layers on a 64x64 player texture, clipped by the avatar box.
        for (int left : new int[]{-100, -500}) {
            Texture layer = new Texture(target.document);
            layer.setAttribute("src", skin.toString());
            layer.setAttribute("style", "position:absolute;left:" + left + "%;top:-100%;width:800%;height:800%;"
                    + "pointer-events:none;image-rendering:pixelated;");
            target.appendChild(layer);
        }
    }

    private static void fallback(Element element, String replacement) {
        String path = element.getAttribute("src");
        Identifier id = path == null ? null : Identifier.tryParse(path);
        if (id == null || Minecraft.getInstance().getResourceManager().getResource(id).isEmpty())
            element.setAttribute("src", replacement);
    }

    public void update(int x, int y) {
        this.icons.update();
        if (!this.slides.isEmpty()) {
            long now = System.nanoTime();
            for (Slideshow slide : this.slides) slide.advance(now);
        }
        if (this.layers.isEmpty()) return;
        if (x == -1 && y == -1) {
            Minecraft mc = Minecraft.getInstance();
            x = (int) mc.mouseHandler.getScaledXPos(mc.getWindow());
            y = (int) mc.mouseHandler.getScaledYPos(mc.getWindow());
        }
        if (x == this.previousX && y == this.previousY) return;
        this.previousX = x;
        this.previousY = y;
        Size size = this.document.getViewportSize();
        Position point = this.document.guiToDocumentPosition(new Position(x, y));
        double dx = Math.clamp(point.x * 2 / Math.max(size.width(), 1) - 1, -1, 1);
        double dy = Math.clamp(point.y * 2 / Math.max(size.height(), 1) - 1, -1, 1);
        for (Layer layer : this.layers) {
            int tx = (int) Math.round(dx * layer.amplitude);
            int ty = (int) Math.round(dy * layer.amplitude);
            layer.element.setInlineStyleProperty("transform", "translate(" + tx + "px," + ty + "px)" + layer.base);
        }
    }

    public String debug() {
        int animations = 0, transitions = 0;
        for (Element e : this.document.getElements()) {
            if (Animation.isActive(e)) animations++;
            if (Transition.isActive(e)) transitions++;
        }
        return "animations=" + animations + " transitions=" + transitions + " slides=" + this.slides.size();
    }

    @Override
    public void close() {
        this.slides.clear();
        this.layers.clear();
        this.icons.close();
        for (Element e : this.document.getElements()) Animation.stop(e);
        if (Minecraft.getInstance().isWindowActive() && this.document.getPreviousCursorElement() != null)
            Cursor.resetToDefault();
    }

    private record Layer(Element element, double amplitude, String base) {
    }

    private static final class Slideshow {
        private final Element element;
        private final String[] paths;
        private final boolean random;
        private final long interval, fade;
        private final String opacity;
        private long next;
        private int index;
        private boolean fading;

        Slideshow(Element element, boolean reduced) {
            this.element = element;
            this.paths = element.getAttribute("data-slides").split(",");
            Arrays.setAll(this.paths, i -> this.paths[i].strip());
            this.random = "true".equals(element.getAttribute("data-random"));
            this.index = this.random ? ThreadLocalRandom.current().nextInt(this.paths.length) : 0;
            this.opacity = element.getComputedStyle().opacity;
            int milliseconds = (int) ElementAttributes.number(element, "data-interval", 5000);
            this.interval = reduced || milliseconds <= 0 || this.paths.length < 2 ? 0 : Math.max(250, milliseconds) * 1_000_000L;
            int fadeMs = Math.clamp((int) ElementAttributes.number(element, "data-fade", 0), 0, (int) (this.interval / 2_000_000));
            this.fade = fadeMs * 1_000_000L;
            if (this.fade > 0) element.setInlineStyleProperty("transition", "opacity " + fadeMs + "ms ease");
            this.show();
            this.next = System.nanoTime() + this.interval;
        }

        void advance(long now) {
            if (this.interval == 0 || now < this.next) return;
            if (!this.fading && this.fade > 0) {
                this.element.setInlineStyleProperty("opacity", "0");
                this.fading = true;
                this.next = now + this.fade;
            } else {
                this.index = (this.index + (this.random ? ThreadLocalRandom.current().nextInt(1, this.paths.length) : 1)) % this.paths.length;
                this.show();
                if (this.fading) this.element.setInlineStyleProperty("opacity", this.opacity);
                this.fading = false;
                this.next = now + this.interval;
            }
        }

        private void show() {
            this.element.setAttribute("src", this.paths[this.index]);
            if (this.element instanceof Texture && this.element.hasAttribute("data-fallback"))
                fallback(this.element, this.element.getAttribute("data-fallback"));
        }
    }
}
