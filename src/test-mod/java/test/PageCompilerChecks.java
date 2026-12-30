package test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.iafenvoy.apricityscreens.resource.PageCompiler;
import com.iafenvoy.apricityscreens.resource.ScreenDefinition;
import com.iafenvoy.apricityscreens.resource.Theme;
import com.sun.management.ThreadMXBean;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** Run as a standalone Java main on the testMod classpath with a fresh scratch directory. */
public final class PageCompilerChecks {
    private static final Identifier PAGE = Identifier.parse("checks:fixture");

    static void main(String[] args) throws IOException {
        Path root = Files.createDirectory(Path.of(args[0]));
        Path assets = root.resolve("assets/checks/apricity_screens");
        Files.createDirectories(assets.resolve("screens"));
        Files.createDirectories(assets.resolve("rules"));
        Files.createDirectories(assets.resolve("pages"));
        Files.writeString(assets.resolve("pages/child.html"), "<body><div>child</div></body>");
        Files.writeString(assets.resolve("screens/base.json"),
                "{\"abstract\":true,\"page\":\"checks:child\",\"hotkey\":290,\"parameters\":{\"a\":1,\"b\":2}}");
        Files.writeString(assets.resolve("screens/child.json"),
                "{\"extends\":\"checks:base\",\"parameters\":{\"b\":3}}");
        Files.writeString(assets.resolve("screens/cycle.json"), "{\"extends\":\"checks:cycle\"}");
        Files.writeString(assets.resolve("rules/base.json"),
                "{\"abstract\":true,\"target\":\"minecraft:pause\",\"page\":\"checks:child\",\"mode\":\"decorate\"}");
        Files.writeString(assets.resolve("rules/child.json"), "{\"extends\":\"checks:base\",\"requires\":\"world:exists\"}");
        Files.createDirectories(assets.resolve("components"));
        Files.createDirectories(assets.resolve("data"));
        Files.createDirectories(assets.resolve("documents"));
        Files.createDirectories(assets.resolve("styles"));
        Files.writeString(assets.resolve("styles/local.css"), ":scope { color:#ffffff; }");
        Files.writeString(assets.resolve("data/content.json"), "{\"project\":{\"name\":\"Orchard\"}}");
        Files.writeString(assets.resolve("data/bad.json"), "{broken: [1]}");
        Files.writeString(assets.resolve("components/x.html"), "<as-component src=\"checks:x\"/>");
        Files.writeString(assets.resolve("components/card.html"), "<div id=\"{{scope}}\">{{name}}<as-slot/></div>");
        Files.writeString(assets.resolve("data/items.json"),
                "[{\"name\":\"Zulu\",\"role\":\"art\"},{\"name\":\"Alpha\",\"role\":\"art\"},{\"name\":\"East\",\"role\":\"dev\"}]");
        Files.writeString(assets.resolve("documents/test.md"), """
                # Real heading

                <script>bad()</script>
                [Jump](#real-heading) [Site](https://example.org) [Untrusted](javascript:alert)
                ![icon](checks:textures/icon.png) ![no](https://example.org/test.png)

                | One | Two |
                | --- | --- |
                | **Text** | *Italic* |
                | Left\\|Right | Others |
                Ordinary | prose

                1. Dog
                2. Cat

                ## Other animals

                - Fish
                """);
        try (MultiPackResourceManager manager = manager(root)) {
            Map<Identifier, ScreenDefinition> screens = ScreenDefinition.load(manager);
            ScreenDefinition child = screens.get(Identifier.parse("checks:child"));
            if (screens.size() != 1 || child == null || child.hotkey() != -1 || !child.defaults().equals(Map.of("a","1","b","3")))
                throw new AssertionError("Screen inheritance and cycle isolation");
            List<Theme> rules = Theme.load(manager);
            if (rules.size() != 1 || !rules.getFirst().condition().equals("world:exists"))
                throw new AssertionError("Rule inheritance");
            check(manager, "<as-markdown src=\"checks:test\" toc=\"true\"/>",
                    "id=\"real-heading\"", "scroll_element(real-heading)", "open_url(https://example.org)",
                    "<table", "Left|Right", "Ordinary | prose", "<strong>Text", "<em>Italic", "<texture", "!<script", "!javascript:", "!https://example.org/test.png",
                    "1. Dog", "2. Cat", "• Fish");
            check(manager, "<as-list src=\"checks:items\"><as-style src=\"checks:local\" scoped=\"true\"/><div class=\"{{scope}}\"></div></as-list>",
                    ".as-1 {", "class=\"as-2\"", ".as-3 {");
            check(manager, """
                    <as-list src="checks:items" as="row" sort="name" group="role">
                      <h2>{{row.name}}</h2>
                      <as-list path="row.members" as="member" size="1">
                        <as-component src="checks:card" name="{{member.name}}">{{member.other|?}}</as-component>
                      </as-list>
                    </as-list>""", "<h2>art", "Alpha?", "East?", "!Zulu");
            check(manager, "<as-list src=\"checks:items\" search=\"AlP\" filter=\"role\" equals=\"art\">{{item.name}}</as-list>", "Alpha", "!Zulu", "!East");
            check(manager, "<as-list src=\"checks:items\" page=\"1\" size=\"3\"><as-empty>Empty</as-empty></as-list>", "Empty");
            check(manager, "<as-component src=\"checks:missing\">Fallback</as-component>", "Fallback");
            check(manager, "<div>{{unsafe}}</div>", "&lt;img", "!<img");
            check(manager, """
                    <a HREF = "https://example.org/?a=1&amp;b=2">site</a>
                    <a href='#intro'>anchor</a><a href="screen:checks:page">x</a>
                    """, "data-as-link", "! href=", "! HREF", "screen:checks:page");
            check(manager, """
                    <as-list src="checks:items" size="2" page="100" clamp="true" pager="nav">{{item.name}}</as-list>
                    {{nav.page}}-{{nav.pages}}-{{nav.total}}-{{nav.next}}-{{nav.previous}}
                    """, "East", "!Zulu", "1-2-3-false-true");
            check(manager, "<as-data src='checks:content' path='project' as='project'>{{project.name}}</as-data>{{project.name|outside}}", "Orchardoutside");
            String local = PageCompiler.compile(manager, PAGE,
                    "<body><as-list bind='list:colors'>{{item}}</as-list></body>", Map.of("__list.colors","[\"green\"]"));
            if (!local.contains("green")) throw new AssertionError(local);
            for (String invalid : List.of("<input type='file'>", "<model></model>", "<a href='action:copy'>x</a>",
                    "<a href='#x' data-click='back()'>x</a>", "<a href='#x' href='#y'>x</a>",
                    "<as-component src=\"checks:x\"/>", "<as-style src=\"checks:../secret\"/>",
                    "<as-list src=\"checks:bad\"></as-list>", "<img data-slides=\"/good.png,https://example.org/test.png\">",
                    "<img data-fallback=\"../private.png\">", "<div onclick=\"bad()\"></div>",
                    "<img src=\"https://example.org/a.png\">", "<img src=\"/a/../b.png\">", "<script>x</script>",
                    "<div style=\"background:url(https://example.org)\"></div>", "<a href=\"file:///private\">bad</a>",
                    "<div id=\"dup\"></div><span id=\"dup\"></span>")) {
                try {
                    check(manager, invalid);
                    throw new AssertionError("Not rejected " + invalid);
                } catch (IllegalArgumentException expected) {
                    // Correct rejection.
                }
            }
            for (int n : new int[]{10, 100, 1000, 10000}) benchmark(manager, assets, n);
        }
        try (MultiPackResourceManager empty = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of())) {
            benchmarkReload(empty, "empty", 0, 0);
        }
        for (int i = 1; i < args.length; i++) pack(Path.of(args[i]));
        System.out.println("PAGE_COMPILER_PASS");
    }

    private static MultiPackResourceManager manager(Path root) {
        PathPackResources pack = new PathPackResources(new PackLocationInfo("checks", null, PackSource.DEFAULT, Optional.empty()), root);
        // The production PathPackResources.validatePath requires an active FMLLoader.
        // The standalone test only exposes files indexed under its fixture roots.
        Map<Identifier, Resource> files = new HashMap<>();
        Path assets = root.resolve("assets");
        try (Stream<@NotNull Path> paths = Files.list(assets)) {
            for (Path namespace : paths.toList()) {
                Path source = namespace.resolve("apricity_screens");
                if (!Files.isDirectory(source)) continue;
                try (Stream<@NotNull Path> entries = Files.walk(source)) {
                    for (Path path : entries.filter(Files::isRegularFile).toList()) {
                        Identifier id = Identifier.fromNamespaceAndPath(namespace.getFileName().toString(), namespace.relativize(path).toString().replace('\\', '/'));
                        files.put(id, new Resource(pack, () -> Files.newInputStream(path)));
                    }
                }
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of()) {
            @Override public @NonNull Optional<Resource> getResource(@NonNull Identifier id) {
                return Optional.ofNullable(files.get(id));
            }
            @Override public @NonNull Map<Identifier, Resource> listResources(@NonNull String path, @NonNull Predicate<Identifier> filter) {
                Map<Identifier, Resource> result = new HashMap<>();
                files.forEach((id, resource) -> {
                    if (id.getPath().startsWith(path + "/") && filter.test(id)) result.put(id, resource);
                });
                return result;
            }
        };
    }

    private static void check(MultiPackResourceManager manager, String snippet, String... conditions) {
        String html = PageCompiler.compile(manager, PAGE, "<body>" + snippet + "</body>", Map.of("unsafe", "<img src='bad'>"));
        for (String test : conditions) {
            if (test.startsWith("!") ? html.contains(test.substring(1)) : !html.contains(test))
                throw new AssertionError(test + " failed in " + html);
        }
    }

    private static void benchmarkReload(MultiPackResourceManager manager,String label,int rules,int screens) {
        long[] samples = new long[100];
        ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long bytes=0;
        for (int i=-10;i<samples.length;i++) {
            long before=bean.getCurrentThreadAllocatedBytes();
            long start=System.nanoTime();
            if (Theme.load(manager).size()!=rules || ScreenDefinition.load(manager).size()!=screens)
                throw new AssertionError(label+" definition count");
            if (i>=0) {
                samples[i]=System.nanoTime()-start;
                bytes+=bean.getCurrentThreadAllocatedBytes()-before;
            }
        }
        Arrays.sort(samples);
        System.out.printf(Locale.ROOT,"reload=%s mean_us=%.2f p50_us=%.2f p95_us=%.2f p99_us=%.2f max_us=%.2f allocated_bytes_per_reload=%d%n",
                label,Arrays.stream(samples).average().orElseThrow()/1e3,samples[49]/1e3,samples[94]/1e3,samples[98]/1e3,samples[99]/1e3,bytes/samples.length);
    }

    private static void pack(Path root) throws IOException {
        try (MultiPackResourceManager manager = manager(root)) {
            Map<Identifier, Resource> pages = manager.listResources("apricity_screens/pages", id -> id.getPath().endsWith(".html"));
            if (pages.isEmpty()) throw new AssertionError("No pages in " + root);
            if (root.getFileName().toString().equals("Fieldnotes")) {
                benchmarkReload(manager,"Fieldnotes",2,12);
                ScreenDefinition index=ScreenDefinition.load(manager).get(Identifier.parse("fieldnotes:index"));
                if (index.hotkey()!=295 || !index.pause() || !index.escape() || !index.theme().rule().sharedPanorama())
                    throw new AssertionError("Screen metadata");
            }
            int count = 0;
            for (Map.Entry<Identifier, Resource> entry : pages.entrySet()) {
                String raw;
                try (InputStream input = entry.getValue().open()) {
                    raw = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                }
                for (String language : List.of("en_us", "zh_cn")) {
                    try {
                        String result = PageCompiler.compile(manager, entry.getKey(), raw, Map.of("variant", "azure", "language", language));
                        if (result.contains("<as-") || result.contains("{{")) throw new AssertionError(entry.getKey());
                        count++;
                    } catch (IllegalArgumentException e) {
                        if (!e.getMessage().contains("Screen required for game:mod_list")) throw e;
                        JsonArray fixture = new JsonArray();
                        for (int i = 0; i < 13; i++) {
                            JsonObject mod = new JsonObject();
                            mod.addProperty("id","sample" + i);
                            mod.addProperty("name",String.format(Locale.ROOT,"Sample%02d", i));
                            mod.addProperty("version","1.0");
                            fixture.add(mod);
                        }
                        for (String page : List.of("0", "1", "999")) {
                            String result = PageCompiler.preview(manager, entry.getKey(), raw,
                                    Map.of("language", language, "page", page, "variant", "azure"),
                                    Map.of(Identifier.parse("game:mod_list"), fixture));
                            boolean first = page.equals("0");
                            if (result.contains("Sample12") == first || result.contains("Sample00") != first
                                    || !result.contains("data-enabled=\"" + first + "\" data-click='[{\"action\":\"add\",\"value\":\"page,1\"}"))
                                throw new AssertionError("Pager " + page + ": " + result);
                        }
                        System.out.println("PASS snapshot list " + entry.getKey() + " " + language);
                        count++;
                    }
                }
            }
            System.out.println("Pack " + root.getFileName() + " passed compilations " + count);
        }
    }

    private static void benchmark(MultiPackResourceManager manager, Path assets, int n) throws IOException {
        StringJoiner rows = new StringJoiner(",", "[", "]");
        for (int i = 0; i < n; i++) rows.add("{\"name\":\"Entry " + i + "\",\"id\":" + i + "}");
        Files.writeString(assets.resolve("data/items.json"), rows.toString());
        PageCompiler.clear();
        String page = "<body><as-list src=\"checks:items\" size=\"32\" page=\"{{page}}\"><div>{{item.name}}</div></as-list></body>";
        long start = System.nanoTime();
        String first = PageCompiler.compile(manager, PAGE, page, Map.of("page", "0"));
        long cold = System.nanoTime() - start;
        if (first.split("<div>").length - 1 != Math.min(32, n)) throw new AssertionError("Incorrect first page");
        ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long[] samples = new long[200];
        long bytes = 0;
        for (int i = -40; i < samples.length; i++) {
            int p = Math.floorMod(i, (n + 31) / 32);
            Map<String, String> vars = Map.of("page", Integer.toString(p));
            long before = bean.getCurrentThreadAllocatedBytes();
            long begin = System.nanoTime();
            String html = PageCompiler.compile(manager, PAGE, page, vars);
            long duration = System.nanoTime() - begin;
            if (i >= 0) {
                samples[i] = duration;
                bytes += bean.getCurrentThreadAllocatedBytes() - before;
            }
            if (!html.contains("Entry " + p * 32 + "</div>") || html.split("<div>").length > 33)
                throw new AssertionError("Incorrect page " + p);
        }
        Arrays.sort(samples);
        System.out.printf(Locale.ROOT, "n=%d first_us=%.2f mean_us=%.2f p50_us=%.2f p95_us=%.2f p99_us=%.2f max_us=%.2f allocated_bytes_per_compile=%d%n",
                n, cold / 1e3, Arrays.stream(samples).average().orElseThrow() / 1e3,
                samples[99] / 1e3, samples[189] / 1e3, samples[197] / 1e3, samples[199] / 1e3, bytes / samples.length);
    }
}
