package com.iafenvoy.apricityscreens.client;

import com.iafenvoy.apricityscreens.ApricityScreens;
import com.iafenvoy.apricityscreens.resource.PageCompiler;
import com.iafenvoy.apricityscreens.resource.Theme;
import com.iafenvoy.apricityscreens.runtime.action.ActionQueue;
import com.sighs.apricityui.parser.HTML;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Validates expanded event attributes without invoking any action or provider.
 */
final class PageDiagnostics {
    private static final Set<String> EVENTS = Set.of("click", "right", "double", "enter", "leave", "press",
            "release", "activate", "focus", "blur", "input", "open", "loaded", "close", "tab", "at-scroll",
            "change", "tick", "resume", "suspend", "resize");

    private static final Set<String> ACTIONS = Set.of(
            "set", "compute", "toggle", "unset", "add", "subtract", "multiply", "divide",
            "list_set", "list_insert", "list_replace", "list_remove", "list_clear",
            "open_screen", "close", "back", "root", "refresh", "scroll_to", "scroll_element", "popup",
            "dismiss", "copy", "open_url", "reset", "enable_layout", "disable_layout", "toggle_layout",
            "set_input", "toast", "focus", "show", "hide", "add_class", "remove_class", "toggle_class",
            "tab", "update", "cancel_pending", "toggle_visible", "animate", "pause_animation",
            "resume_animation", "toggle_animation", "reset_animation", "sound", "stop_sound", "music",
            "stop_music", "next", "previous", "pause", "resume");

    private PageDiagnostics() {
    }

    static void inspect(ResourceManager manager, Theme theme, Map<String, String> defaults) {
        LinkedHashSet<String> languages = new LinkedHashSet<>();
        languages.add(Minecraft.getInstance().getLanguageManager().getSelected());
        languages.add("en_us");
        languages.add("zh_cn");
        Map<String, String> variants = theme.rule().languageVariants();
        variants.keySet().stream().filter(code -> !code.equals("default")).limit(16).forEach(languages::add);
        for (String code : languages) {
            try {
                HashMap<String, String> vars = new HashMap<>(defaults);
                vars.put("language", code);
                String variant = variants.getOrDefault(code, variants.getOrDefault("default", code));
                if (!variant.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("Invalid language " + variant);
                String raw = theme.html().replace("{{variant}}", "default").replace("{{language}}", variant);
                validate(PageCompiler.compile(manager, theme.rule().page(), raw, vars));
            } catch (RuntimeException failure) {
                String reason = failure.toString();
                if (reason.contains("Screen required for ")) {
                    ApricityScreens.LOGGER.debug("Live provider required for {} [{}]", theme.id(), code);
                } else ApricityScreens.LOGGER.warn("Preflight {} [{}]: {}", theme.id(), code, reason);
            }
        }
    }

    static void validate(String html) {
        for (HTML.TemplateTag tag : HTML.templateTags(html)) {
            if (tag.closing()) continue;
            for (Map.Entry<String, String> entry : tag.attributes().entrySet()) {
                String key = entry.getKey();
                if (!key.startsWith("data-") || !EVENTS.contains(key.substring(5)) || entry.getValue().isBlank())
                    continue;
                try {
                    for (ActionQueue.Step step : ActionQueue.parse(entry.getValue())) {
                        if (!ACTIONS.contains(step.action()) && !step.action().contains(":"))
                            throw new IllegalArgumentException("Unknown action " + step.action());
                        if (step.action().equals("open_url")) PageRuntime.checkedLink(step.value());
                        if (step.action().equals("open_screen"))
                            Identifier.parse(step.value().split(",", 2)[0].strip());
                    }
                } catch (RuntimeException failure) {
                    throw new IllegalArgumentException("<" + tag.name() + "> #" + tag.attributes().getOrDefault("id", "?")
                            + " " + key + " " + failure.getMessage(), failure);
                }
            }
        }
    }
}
