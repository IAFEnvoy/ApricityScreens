# Independent screens for pack authors and Java integrations

For Minecraft 26.1.2, NeoForge and Apricity Screens 1.0-beta.4. See [native themes, slots and adapters](README.md) and the [Fieldnotes example](../examples/README.md).

## Create a screen

In Apricity Screens 1.0-beta.4 for Minecraft 26.1.2, a client pack can open a new screen without a Java class. Keep the ZIP’s `pack.mcmeta` and `assets` at its root.

### Explore Fieldnotes

[Fieldnotes files and installation](../examples/README.md)

Enable it above other title themes. Choose **Journal** or press `F6`. Follow **Trail guide → About → Contributors**, hover a portrait to pause the roll, then choose **Solid** for a plain backdrop. Escape retraces your steps. Use **Specimens** inside a world to request a model. Music starts only when you choose Play. The pack includes original illustrations, fictional names and reserved example addresses.

### Add a page

Extract the ZIP into its own resource pack folder. Disable the ZIP copy. Create these files under `assets/example/apricity_screens/`.

`screens/notice.json`

```json
{
  "title": "screen.example.notice",
  "page": "example:notice",
  "background": "vanilla",
  "hotkey": 296,
  "parameters": {"edition": "Spring"}
}
```

`pages/notice.html`

```html
<!DOCTYPE html>
<html><head><meta name="aui-viewport" content="mode=gui">
<style>
body { margin:0; width:100vw; height:100vh; background-color:#14282e; color:#fff; }
.line { position:absolute; left:25vw; width:50vw; height:22px; text-align:center; }
.return { cursor:pointer; user-select:none; background-color:#315857; }
</style></head><body>
<div class="line" style="top:30vh">{{edition}} survey</div>
<div class="line return" style="top:55vh" data-click="back()">Back</div>
</body></html>
```

`assets/example/lang/en_us.json`

```json
{"screen.example.notice":"Survey notes"}
```

Enable the unpacked folder. Press `F3+T` and then `F7` on the title screen. To add an entry to a [title theme](README.md), place this in free space inside its body.

```html
<div style="position:absolute;left:4vw;top:80vh;width:80px;height:20px;cursor:pointer"
     data-click="open_screen(example:notice)">Survey</div>
```

### Definition fields

The path `screens/notice.json` supplies the screen ID `example:notice`. A different screen can reuse the same HTML.

| Field | Type and default | Meaning |
| --- | --- | --- |
| `page` | Required resource ID | HTML under `pages/` |
| `title` | String, screen ID | Minecraft translation key |
| `background` | String, `transparent` | `vanilla`, `shared` or `transparent`. Paint a private background on the body. |
| `shared_panorama` | Boolean, false | Supplies `shared` when `background` is absent. Provide a [panorama rule](README.md). |
| `pause_game` | Boolean, true | Requests single-player pause |
| `close_on_escape` | Boolean, true | Keep an accessible Back action if disabled |
| `hotkey` | Integer, −1 | GLFW F1–F25, excluding F8. Active in game, on the title and pause menus and inside custom screens. Enable allowFullOverride. |
| `requires` | String, empty | [Entry condition](#actions-and-data) |
| `parameters` | Object, empty | Default scalar strings, overridden by caller values |
| `language_variants`, `palette` | Optional map and ID | [Language mapping and palette](README.md) |
| `on_open`, `on_close` | Optional actions | Lifecycle hooks |
| `exit_ms` | Integer, 0 | Delay returning for a CSS exit transition, up to 2,000 ms |

Use `body[data-closing="true"]` for the exit style and a matching CSS transition duration. Set `reduceMotion = true` in `config/apricity_screens-client.toml` to skip the exit delay and automatic scrolling.

### Upgrade from beta.3

Keep `rules/` for existing screens, `data-action` for Minecraft widgets and `data-bind` for text. Add `screens/` only for independent screens. Put new interactions on separate elements with `data-click`. Keep native container controls and slots in the original theme. Close the container before opening another page. Avoid repeating ancestor IDs or building chains longer than 16 screens.

Review old pages for duplicate IDs, script handlers, unsupported link protocols and external image URLs. Use local images, [components](#components-lists-and-markdown) and a user-activated `open_url`. Reloading resources invalidates old page definitions. Save durable choices in preferences. If the title menu becomes inaccessible, use [emergency recovery](README.md).

## Components, lists and Markdown

Start with the [Fieldnotes ZIP](#create-a-screen) and edit a folder copy. Here is the layout for the `fieldnotes` namespace. All `as-` directives use quoted attributes. Supply resource IDs without extensions.

```text
pack.mcmeta
assets/
  apricityui/apricity/fieldnotes/rowan.png
  fieldnotes/
    lang/en_us.json
    apricity_screens/
      rules/title.json
      screens/contributors.json
      pages/contributors.html
      components/people.html
      components/zh_cn/contributors.html
      templates/sheet.html
      styles/paper.css
      data/contributors.json
      data/zh_cn/contributors.json
      documents/guide.md
```

### Share a layout

Put `<as-style src="fieldnotes:paper"/>` in the page head to embed `styles/paper.css` once per compilation. Use CSS variables on `body` for colors. Prefix component selectors with a wrapper class because CSS applies to the whole document.

`templates/box.html`

```html
<div class="survey-box" id="{{scope}}-box">
  <div>{{title|Notice}}</div>
  <as-slot>Nothing here yet.</as-slot>
</div>
```

`Inside a page body`

```html
<as-template src="fieldnotes:box" title="Survey">
  <as-component src="fieldnotes:people">Roster unavailable</as-component>
</as-template>
```

Template and component parameters are local. Slot content uses the caller’s scope. The nested text is the fallback for a missing component. Pass a different namespace in `src` to share files between installed packs. The compiler tries a language subfolder first, then the unqualified file. Each lookup uses Minecraft pack precedence. Override localized variants explicitly. Reference cycles and duplicate IDs reject the page. Use `{{scope}}` in repeated IDs.

### Add a contributor

Append a record to `groups[].members` in both roster files. Update its role and description for each language. Save the avatar as `assets/apricityui/apricity/fieldnotes/pine.png`. Omit `website` to hide the link.

```json
{
  "name": "Pine",
  "role": "Cartography",
  "description": "Drew the lake map.",
  "avatar": "/fieldnotes/pine.png",
  "website": "https://example.org/pine"
}
```

The sample’s `components/people.html` uses the following pattern. The loop index starts at zero on each page. Substitutions are HTML escaped. Keep action names and resource paths under the pack author’s control.

```html
<as-list src="fieldnotes:contributors" path="groups" as="g">
  <div>{{g.name}}</div>
  <as-list path="g.members" as="m" sort="name" size="16">
    <img src="{{m.avatar}}" style="width:24px;height:24px">
    <div>{{m.index}}. {{m.name|Anonymous}}</div>
    <as-if path="m.website">
      <div data-click="open_url({{m.website}})">Website</div>
    </as-if>
    <as-empty>No members</as-empty>
  </as-list>
</as-list>
```

| Attribute | Selection behavior |
| --- | --- |
| `src`, `bind`, `path` | JSON file, structured provider or local array. Use dotted `path` for nested fields, omit for a root array. |
| `as` | Alias, defaults to `item` |
| `filter`, `equals` | Match a field’s string value. Default match is `true`. |
| `search`, `search-by` | Case-insensitive substring across direct scalar fields or one field |
| `sort`, `order` | Sort by field, ascending unless `desc` |
| `group` | Create groups with `name` and `members` before paging |
| `page`, `size` | Zero-based page, 32 rows by default, 1–128 per page |

`as-if` checks a scalar at expansion. Empty values, `0` and `false` hide it. Use `equals` for an exact match. Use `data-if` for live changes. For large lists, set `page="{{page|0}}"`, change the variable and call `refresh()`. The sample mod index uses `bind="game:mod_list"`. Recompiling on every frame wastes work.

The compiler limits a JSON file to 4 MiB, an input array to 50,000 entries, and one expansion to 512 rendered rows, 8,192 tags and 1 MiB of markup. Nested loops share these limits. Split large groups or page the inner list.

### Write a guide

```html
<div data-scroll="guide" style="height:65vh;overflow-y:auto">
  <as-markdown src="fieldnotes:guide" toc="true"/>
</div>
```

Edit `documents/guide.md` or `documents/zh_cn/guide.md`. Use headings, paragraphs, emphasis, ordered or unordered lists, quotes, rules, inline and fenced code, and pipe tables. Write `![Map](fieldnotes:textures/map.png)` for a local PNG. Give `.as-image` explicit dimensions. Raw HTML is escaped. Use HTTPS for external links and `[Return](#trail-map)` for a heading named Trail map. Assign a unique `prefix` when embedding several documents.

Style `.as-markdown`, `.as-heading`, `.as-table`, `.as-link` and `.as-toc` in shared CSS. Reload with `F3+T`. If no content appears, verify the active language, path, spelling and current page number before checking the [log](README.md).

## Actions and data

Use these attributes in a [custom screen](#create-a-screen). Keep Minecraft widget mappings on separate `data-action` nodes. Write `name(value)` for one action or put JSON inside single quotes for a sequence.

```html
<div data-click='[{"action":"set","value":"seen,true"},{"action":"sound","value":"minecraft:ui.button.click","if":"var:seen","delay_ms":100,"on_error":"continue"}]'>OK</div>
<div data-if='{"and":["world:exists",{"not":"game:paused"},{"or":["player:mode=creative","player:level>=5"]}]}'>
  <div data-bind="player:position" data-default="—"> </div>
</div>
<input data-input="set(search,$input)">
<div data-click="refresh()">Search</div>
```

### Events and lifetime

- `data-click`, `data-right`, `data-double` and keyboard `data-activate` carry a user gesture. Enter or Space falls back to `data-click`.
- `data-enter`, `data-leave`, `data-press`, `data-release`, `data-focus`, `data-blur` and `data-input` receive interaction events. Use `tabindex` for ordering.
- Put `data-open`, `data-loaded`, `data-close` and `data-tab` on `body`. Open initializes a page once. Loaded runs when the overlay is gone after mounting. Close runs once on final exit. A controlled child or a rebuild suspends the visit. Definition actions override the corresponding body attributes.
- `if` gates a step. `delay_ms` postpones the remaining sequence for up to 60 seconds and loses gesture authorization. Failure stops the sequence unless `on_error` is `continue`. Use at most 32 steps. Document disposal cancels pending work. Limit close actions to variable writes and audio stops.

### Action reference

| Action | Behavior |
| --- | --- |
| `open_screen(example:notice,edition=Spring)` | Open a definition, a registered factory, `minecraft:options`, `minecraft:language` or `minecraft:worlds` outside a world |
| `back()`, `close()`, `root()` | Go back, close, or leave the navigation chain |
| `open_url(https://example.org)`, `copy(text)` | Confirm an HTTPS link in Minecraft or write the clipboard. Like navigation and refresh, these require a direct gesture. |
| `popup(id)`, `dismiss()` | Open an overlay or close the top one |
| `set(key,value)`, `toggle(key)`, `add(key,1)`, `multiply(key,2)` | Write a scalar, invert truth or calculate |
| `tab(news)`, `toggle_visible(id)` | Set `screen:tab` or switch display |
| `update()`, `refresh()`, `reset()` | Invalidate cached values, recompile the page, restore local defaults |
| `scroll_to(people,0,40)`, `scroll_element(id)` | Set region x/y offsets or reveal an element |
| `animate(id,pulse)` | Toggle a CSS class |
| `sound(id)`, `stop_sound(id)` | Play or stop a page effect |
| `music(id)`, `pause()`, `resume()`, `previous()`, `next()`, `stop_music()` | Control a page playlist |

Use `var:seen` for a local value, `session:seen` across a custom chain and `pref:seen` for a client preference. Bare write keys mean local variables. Sessions and preferences use the page namespace. Preferences use `config/apricity_screens-preferences.json`, up to 512 entries and 256 characters per value. Changes are batched for 100 ticks. Never store secrets.

### Conditions and bindings

`data-if` controls display, `data-enabled` gates activation and `data-class-if` toggles the `data-class` token (default `active`). Read text with `data-bind` and supply `data-default` for empty results. Use `data-bind-src` on `<texture>` only for local image identifiers.

```html
<div data-if='{"mod":"neoforge","range":"[26.1.2,)"}'>NeoForge</div>
<div data-class-if='{"bind":"var:name","op":"starts_with","value":"A","default":""}'
     data-class="selected">A</div>
```

An empty string, `0` and `false` are false. Prefix `!` to invert. Compare strings with `=`, `==` or `!=` and numbers with `<`, `<=`, `>` or `>=`. JSON `op` also accepts `contains`, `starts_with` and `ends_with`. Combine lower and upper bounds using `and`. Use Maven version ranges for mods.

- `game:version`, `game:loader`, `game:loader_version`, `game:mods`, `game:mod_list`, `game:language`, `game:packs`, `game:scale`, `game:width`, `game:height`, `game:fps`, `game:paused`
- `player:exists`, `player:name`, `player:avatar`, `player:mode`, `player:health`, `player:hunger`, `player:level`, `player:position`, `player:biome`
- `world:exists`, `world:singleplayer`, `world:multiplayer`, `world:server`, `world:dimension`, `world:time`
- `screen:title`, `screen:page`, `screen:current`, `screen:parent`, `screen:tab`, `screen:width`, `screen:height`
- `music:track`, `music:index`, `music:state`, `scroll:id`, `bottom:id`, `visible:id`, `empty:game:mod_list`
- `mod:loaded/id`, `mod:name/id`, `mod:version/id`, `mod:authors/id`, `mod:description/id`, `mod:icon/id`, `mod:homepage/id`

Replace `id` with the actual identifier. Window dimensions are physical pixels, screen dimensions use GUI units. A player avatar binding points to a skin texture. Mod icons may be loader-relative metadata. Allow empty fields. See [container bindings](README.md) and [custom providers](#client-java-api).

### Panels and scrolling

```html
<div data-click="popup(help)">?</div>
<div id="help" data-popup="modal" data-draggable="true"
     style="position:absolute;left:25vw;top:30vh;width:50vw;height:40vh;background-color:#274d4e">
  <div data-click="dismiss()">OK</div>
</div>
<div data-scroll="people" data-auto-scroll="12" data-loop="true" data-pause-hover="true"
     data-threshold="0.8" data-at-scroll="set(read,true)" style="height:60vh;overflow-y:auto">
  <as-markdown src="fieldnotes:guide"/>
</div>
```

Use `data-popup="panel"` for a nonmodal panel. Use `data-display="flex"` to restore flex layout. Region names must be unique. Speed is in pixels per second. Use negative values to reverse and `data-axis="x"` with horizontal overflow for sideways motion. Wheel and keyboard input temporarily take over. Use `set(paused,true)` and `set(paused,false)` to pause and resume. Home, End, Page Up, Page Down and arrow keys operate on a region.

### Previews and audio

```html
<div style="width:24px;height:24px" data-item="minecraft:diamond"
     data-count="3" data-glint="true"></div>
<div style="width:96px;height:72px" data-entity="minecraft:pig"
     data-spin="15" data-scale="1" data-fallback="—"></div>
<div data-click='{"action":"music","value":"minecraft:music.menu,minecraft:music.creative","loop":true,"volume":0.6,"fade_ms":800}'>Play</div>
```

Preview items are display-only. `data-tooltip` supplies a translation key. In a world, `data-components` accepts a JSON object with `minecraft:damage`, `minecraft:dyed_color`, `minecraft:enchantment_glint_override`, `minecraft:custom_model_data` or `minecraft:enchantments`. Use `minecraft:player` or a vanilla living entity. Drag to rotate, set `data-yaw` and `data-pitch`, or use `data-follow="true"`. Provide a fallback outside worlds.

Music accepts up to 32 sound event IDs. Set `volume` from 0 to 1, `fade_ms` from 0 to 10,000 and boolean `random` or `loop`. Set `shared` on identical playlists in consecutive pages of the same namespace for a handoff. Volume settings still apply. No audio is bundled in Fieldnotes.

Outside a world the item preview can use `textures/item/<path>.png` as a fallback. Some items have no such texture.

### Local images and motion

```html
<div data-avatar="player" style="width:24px;height:24px;border-radius:12px"></div>
<texture data-mod-icon="neoforge" style="width:18px;height:18px"></texture>
<img src="/fieldnotes/rowan.png" style="width:28px;height:28px;object-fit:contain"
     data-slides="/fieldnotes/rowan.png,/fieldnotes/moss.png" data-interval="5000"
     data-fade="300" data-random="true" data-fallback="/fieldnotes/fern.png">
```

Use a default `src` for missing mod icons. The player portrait uses the default skin outside worlds. Slide timing uses milliseconds. Set `data-interval="0"` with random selection for a single image. Use `data-splashes="One|Two"` for random text, `data-parallax="6"` for pointer motion in pixels and `data-stagger="60"` for the delay increment in milliseconds between animated children.

Use `cancel_pending()` to clear delayed actions. To recompile a list when Java publishes new values, add `data-watch="survey:routes"` to the body. Watch at most 16 comma-separated provider IDs. Prefer [event-driven data](#client-java-api) for this purpose.

## Client Java API

Add the Apricity Screens 1.0-beta.4 JAR to the development client’s compile and runtime classpaths, together with ApricityUI 1.3.3-fix.1. Compile with Java 25 for NeoForge 26.1.2. Keep the following code in a client-only class. Register once on the client thread during initialization. Duplicate IDs are rejected.

### Connect a list

Create [example:notice](#create-a-screen) first. Call `SurveyPages.register()` and then `SurveyPages.update()` before opening the page containing the list.

```java
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.iafenvoy.apricityscreens.api.CustomScreens;
import com.iafenvoy.apricityscreens.api.PageExtensions;
import com.iafenvoy.apricityscreens.api.ScreenBindings;
import net.minecraft.resources.Identifier;
import java.util.Map;

final class SurveyPages {
  private static final Identifier ROUTES = Identifier.parse("survey:routes");

  static void register() {
    ScreenBindings.text(Identifier.parse("survey:caption"), screen -> "Routes");
    ScreenBindings.register(ROUTES, ScreenBindings.Refresh.EVENT,
        screen -> new JsonArray());
    PageExtensions.condition(Identifier.parse("survey:ready"),
        (ctx, value) -> !ScreenBindings.value(ROUTES, ctx.screen()).getAsJsonArray().isEmpty());
    PageExtensions.action(Identifier.parse("survey:show"), (ctx, edition) ->
        ctx.userGesture() && edition.matches("[a-z]{1,16}") &&
        CustomScreens.open(Identifier.parse("example:notice"), Map.of("edition", edition)));
  }

  static void update() {
    JsonObject route = new JsonObject();
    route.addProperty("name", "Ridge");
    JsonArray routes = new JsonArray();
    routes.add(route);
    ScreenBindings.publish(ROUTES, routes);
  }
}
```

```html
<div data-bind="survey:caption"> </div>
<as-list bind="survey:routes" as="r"><div>{{r.name}}</div></as-list>
<div data-enabled='{"test":"survey:ready"}' data-click="survey:show(spring)">Open</div>
```

The `EVENT` policy reads again after `ScreenBindings.invalidate()`. Calling `publish` replaces an event provider with a snapshot and invalidates it. `PAGE` suits immutable data, `SECOND` suits counters and `TICK` suits live health. Return JSON primitives for text, numbers, booleans and image resource IDs. Read JSON objects and arrays with `ScreenBindings.value` and treat them as immutable. Use `refresh()` for compiled rows after changing a list.

### Open and observe a screen

```java
boolean opened = CustomScreens.open(Identifier.parse("example:notice"),
    Map.of("edition", "Autumn"));
```

Check the return value before assuming the screen opened. Missing resources, blocked parents or recursive navigation can reject the request. `CustomScreens.parent(screen)` may return null. Use `back()` to return one level and `root()` to leave the custom chain.

`CustomScreens.register(id, parent -> new SurveyScreen(parent))` exposes your own screen factory to resource packs. Handle a null parent in a world. Reserve a unique namespace. Keep [adapters](README.md) for restyling existing screens.

`CustomScreens.listen((id, attached) -> …)` observes page attachment and disposal. `CustomScreens.onReload(() -> …)` observes client resource reloads. Close both returned handles when your integration ends. Do not retain frame objects or screen references. Use [ScreenStyles](README.md) to supply a palette.

Validate resource pack arguments even when a user activated the action. Limit conditions to side-effect-free reads. Never expose scripting, commands, arbitrary paths, class loading or account data.

### Register a local element

Use `CustomScreens.element(Identifier.parse("survey:badge"), com.sighs.apricityui.init.Element::new)` during client registration to make `<asx-survey-badge></asx-survey-badge>` available to HTML. Replace the constructor with a passive ApricityUI subclass accepting `Document` and a tag name. Both ID parts admit only lowercase letters, digits and underscores.

## HTML links and controlled navigation

~~~html
<a href="https://example.org">Website</a>
<a href="#credits">Jump to credits</a>
<a href="screen:fieldnotes:contributors">Contributors</a>
<a href="action:back">Back</a>
~~~

Use a single destination per link. Do not combine `href` with `data-action`, `data-click` or `data-activate`. Use the CSS selector `a` or a class because the compiler replaces the attribute before creating the AUI document. External addresses require a user gesture, an HTTPS host without credentials and Minecraft confirmation. Put fragment targets inside a scrolling container. The other navigation shortcuts are `action:root` and `action:close`.

The additional built-in destinations are `minecraft:accessibility`, `minecraft:sound` and `minecraft:multiplayer`. Multiplayer requires an eligible account outside a world and respects the warning setting. Use vanilla selection menus for worlds and servers. A successful navigation ends the source sequence. A rejected request can run the remaining steps with `on_error: "continue"` if its source is still active.

## Live controls

~~~html
<body data-tick="add(seconds,1)" data-interval-ms="1000">
  <section data-layout="notes">
    <input id="query" data-input="set(search,$input)">
    <span data-bind="var:search"></span>
  </section>
  <button data-click="toggle_layout(notes)">Notes</button>
  <button data-click="set_input(query,Apple)">Fill input</button>
  <button data-click="focus(query)">Focus</button>
  <button data-click="toast(Saved)">Notify</button>
</body>
~~~

- Group nodes with `data-layout`. Use `enable_layout`, `disable_layout` or `toggle_layout` and test `layout:notes`. Set `data-layout-enabled="false"` for an initially hidden group. Keep popups and conditional nodes inside a group instead of assigning both roles to the same element.
- Use `show(id)`, `hide(id)`, `add_class(id,token)`, `remove_class` and `toggle_class` on ordinary nodes. Use CSS for visual changes. `set_input` edits a non-password DOM value. It does not synthesize keyboard input.
- `refresh(id)` resamples existing bindings and conditions under one ID. `refresh()` recompiles rows and templates. `reset()` also restores tracked fields and scroll offsets.
- Pair `data-observe="player:level"` with `data-change="set(changed,true)"`. The first sample establishes the baseline. Up to 64 observers sample on page updates. Body timers use 50–10,000 ms intervals, default 1,000. Neither event carries gesture privileges. A toast needs direct activation and allows up to 120 characters, at most once per second.
- For repeated Minecraft widget keys use `data-action="menu.example@2"` for the second occurrence. A zero-based `#index` takes priority. Unqualified keys select the first occurrence. Use stable DOM IDs and `tabindex` for focus restoration. `disabled` and `data-enabled` constrain activation without overriding a vanilla restriction.
- A rule can set `"requires": "world:exists"` or a structured condition. A nonmatching rule yields to the next candidate at selection time. Use `data-if` for live changes.
- In developer mode, F8 shows source hints for expanded components and rows. Ctrl+F8 rereads the active page and its includes from the current pack manager. Failed compilation keeps the old document. Use F3+T for changed rules, definitions, files in archives or pack order. A full reload invalidates visits.

## Scoped data and paging

~~~html
<as-data src="example:guide" as="guide">
  <h2>{{guide.title}}</h2>
  <as-list path="guide.entries" as="row" size="12" page="{{page|0}}" clamp="true" pager="nav">
    <div>{{row.name}}</div>
  </as-list>
  <button data-enabled="{{nav.next}}" data-click='[{"action":"add","value":"page,1"},{"action":"refresh"}]'>→</button>
</as-data>
~~~

Store the object in `assets/example/apricity_screens/data/guide.json`. Supply a `title` and an `entries` array with a `name` per object. A pager exposes `page`, `pages`, `total`, `next` and `previous` after its list in the same scope. Clamping uses the last available page when a filter reduces the result. Reset your page variable when the search changes. Without `clamp` older packs retain empty out-of-range pages.

## Shared definitions and native targets

Use `"extends": "example:base"` in a rule or a standalone definition. The parent is resolved in the same resource directory, including across namespaces. A base with `"abstract": true` never becomes an entry. Child fields win. `parameters` and `language_variants` merge by key. Arrays replace their parent value. Neither `hotkey` nor `abstract` is inherited. A cycle or more than 16 definitions rejects that chain.

~~~json
{
  "extends": "example:base",
  "title": "screen.example.guide",
  "parameters": {"chapter": "overview"}
}
~~~

The parent file `assets/example/apricity_screens/screens/base.json` can contain `{"abstract":true,"page":"example:guide","background":"shared"}`. Define the referenced HTML page before opening the child.

Additional `minecraft:` destinations include `controls keybinds mouse chat_options fonts skin video credits resource_packs`. Use `stats` and `advancements` with an active player. Selecting a resource pack uses the vanilla confirmation flow and can invalidate the current visit.

Rules can target those destinations and `death connect create_world edit_world progress creative crafting beacon cartography grindstone loom smithing stonecutter hopper dispenser merchant crafter horse lectern` by name. Targeting an existing screen does not authorize constructing it or replacing its inventory logic. Prefer decoration unless the screen has an appropriate adapter.

Use `data-suspend`, `data-resume` and `data-resize` on the body for temporary detachment, return and GUI size changes. Suspension accepts immediate state edits. `screen:resource_progress` reads the latest sampled percentage while the vanilla resource overlay is present. Java integrations can close a `LoadingProgress.watchResources` subscription.

Use `data-animation-group="intro"` for CSS animation groups. Actions `pause_animation(intro)`, `resume_animation(intro)` and `toggle_animation(intro)` set the AUI play state. `reset_animation(intro)` removes the inline override. It does not seek to frame zero. Read the first element's state with `animation_paused:intro`.

Pack markup accepts passive HTML, local resource elements and explicitly registered `asx-` extensions. Raw AUI model nodes, file inputs, active document elements and unknown tags are rejected. Use an ordinary HTML wrapper for custom styling. Existing page media actions remain available for compatibility.
