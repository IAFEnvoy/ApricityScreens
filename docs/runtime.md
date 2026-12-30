# Page events and data

Keep native Minecraft widgets on `data-action`. Use a separate element for page events. A page action accepts a literal call, a JSON object or a JSON array. Use single quotes for the HTML attribute around JSON.

```html
<div data-click="open_screen(fieldnotes:contributors,group=tools)">People</div>
<div data-click='[{"action":"add","value":"page,1"},{"action":"refresh"}]'>Next</div>
<div data-click='{"action":"set","value":"hint,ready","delay_ms":200,"if":"world:exists","on_error":"continue"}'>Prepare</div>
<input data-input="set(query,$input)">
<div data-bind="var:query" data-default="Search"></div>
```

## Events

* Use `data-click`, `data-right`, `data-double`, `data-enter`, `data-leave`, `data-press` and `data-release`. Click runs on pointer press.
* Keyboard activation uses `data-activate` with a fallback to `data-click`. Focus and editing use `data-focus`, `data-blur` and `data-input`. A literal `,$input` suffix in a set action takes the current input value.
* A body can use `data-open` for first mount, `data-loaded` for each mounted document after the loading overlay clears, `data-close` for final visit exit and `data-tab` after a tab change. Screen JSON `on_open` and `on_close` take precedence. Navigation or resize may remount a document with the same page variables.
* Use `data-scroll="feed"` to name a region. `data-at-scroll` runs when progress crosses `data-threshold` upwards. The default threshold is 1.

Vertical regions can use `data-edge-fade="#112233"` to blend into a solid background. Set `data-edge-size` in GUI units (default 12). For form restoration, assign unique IDs to inputs, selects and textareas. The page retains up to 128 fields with values up to 2048 characters, excluding password fields.

A sequence has up to 32 entries. Each step has a required `action` and optional `value`, `if`, `delay_ms` (0 through 60000), and `on_error` (default stop, optional `continue`). The delay applies before the step and postpones the rest of the sequence. Resumed sequences lose user activation. Queues hold up to 32 pending sequences per document. The budget is 64 steps per 50 ms.

Navigation or reload discards the document's queue. World changes invalidate pending actions. The close event may only run immediate variable edits and sound stops. A deferred request may still fail if the screen changes or an entry condition fails.

## Actions

Direct activation means click, right-click, double-click or keyboard activation. Hover, page load, scroll thresholds and delayed steps do not grant it.

| Actions | Behavior |
|---|---|
| `open_screen(id,key=value)`, `back()`, `root()`, `close()` | Open a resource screen or registered destination, return one level, leave the custom chain, or invoke screen close. Optional parameters are comma-separated. Require direct activation. |
| `open_url(https://example.org)`, `copy(text)` | Require direct activation. HTTPS links with a host and without credentials reach vanilla confirmation. |
| `popup(id)`, `dismiss()` | Show an element marked `data-popup="modal"` or `data-popup="panel"`, or dismiss the top layer. Use `data-display="flex"` to specify its open layout. A modal confines page actions to its subtree. ESC dismisses the top layer. |
| `set(name,value)`, `toggle(name)`, `add(name,number)`, `multiply(name,number)` | Store text, invert a boolean or perform finite arithmetic. Results must have magnitude at most 10¹². |
| `tab(name)`, `toggle_visible(id)`, `animate(id,class)` | Select a tab, toggle display, or toggle a CSS class for animation. Reduced motion suppresses the animation action. |
| `update()`, `refresh()`, `reset()`, `cancel_pending()` | Invalidate samples, request a full rebuild on direct activation, reset page variables, or discard pending delayed sequences. Refresh after changes affecting compiled lists. |
| `scroll_to(feed,0,120)`, `scroll_element(id)` | Scroll a named region or reveal an element in its nearest named region. |
| `sound(id)`, `stop_sound(id)` | Play a local sound event or stop matching effects owned by this page. Up to 16 effects can play at once. |
| `music(id)`, `pause()`, `resume()`, `next()`, `previous()`, `stop_music()` | Control page music on Minecraft's music channel. Use comma-separated event IDs for up to 32 tracks. |

```html
<div data-click='{"action":"music","value":"minecraft:music.menu,minecraft:music.creative","volume":0.6,"loop":true,"random":false,"shared":true,"fade_ms":850}'>Play</div>
```

Volume ranges from 0 to 1. Music accepts a fade of up to 10000 ms on start and explicit stop. Random mode randomizes the first track and picks a random next track when looping. A shared playlist can transfer to a matching music request from the same namespace and world within two client ticks. Page disposal otherwise stops playback immediately. Native music is stopped while the page track is active.

## Conditions and bindings

Use `data-if` for visibility, `data-enabled` for page actions, and `data-class-if` with `data-class` for a conditional CSS class. The default class is `active`. A missing value, an empty string, false or zero is false in a truth test. Prefix a test with `!` to invert it. Equality uses strings. Numeric comparisons require finite numbers.

```html
<div data-if="world:exists" data-bind="player:position"></div>
<div data-enabled="var:page>0" data-click="add(page,-1)">Previous</div>
<div data-class="chosen" data-class-if="screen:tab=tools" data-click="tab(tools)">Tools</div>
<div data-if='{"and":[{"mod":"neoforge","range":"[26.1,)"},{"or":["world:singleplayer",{"not":"player:exists"}]}]}'>Available</div>
<div data-if='{"bind":"var:section","op":"starts_with","value":"help","default":"help-home"}'>Help</div>
```

JSON supports `and`, `or`, `not`, `mod` with optional Maven `range`, or `bind` with `op`, `value` and optional `default`. Operators include `=`, `==`, `!=`, `>`, `>=`, `<`, `<=`, `truthy`, `contains`, `starts_with` and `ends_with`. A registered predicate uses `{"test":"demo:can_read","value":"chapter"}`. Entry conditions run before a DOM exists, so element visibility and scroll values are unavailable.

| Group | IDs |
|---|---|
| Client | `game:version`, `game:loader`, `game:loader_version`, `game:mods`, `game:language`, `game:packs`, `game:scale`, `game:width`, `game:height`, `game:fps`, `game:paused` |
| World | `world:exists`, `world:singleplayer`, `world:multiplayer`, `world:server`, `world:time`, `world:dimension` |
| Player | `player:exists`, `player:name`, `player:avatar`, `player:mode`, `player:level`, `player:hunger`, `player:health`, `player:position`, `player:biome` |
| Screen | `screen:title`, `screen:current`, `screen:parent`, `screen:page`, `screen:tab`, `screen:width`, `screen:height`, `scroll:feed`, `bottom:feed`, `visible:element_id`, `empty:game:mod_list` |
| Mods | `game:mod_list` as an array. Replace `demo` in `mod:loaded/demo`, `mod:name/demo`, `mod:version/demo`, `mod:description/demo`, `mod:authors/demo`, `mod:homepage/demo`, `mod:icon/demo`. Missing optional metadata yields an empty value. |
| Music | `music:track`, `music:state`, `music:index` (zero-based) |
| Native | `container:inventory`, `container:rows`, `container:slots`, `anvil:cost`, `furnace:progress`, `brewing:fuel`, `brewing:ticks` |

Window dimensions are physical pixels. Screen dimensions use GUI units. Current and parent screens return class names. Page returns the page resource ID. Avatar identifies the local skin texture. Mod icon metadata is a logo file name and may need the mod icon renderer. For an image provider returning a local resource ID, use `<texture data-bind-src="demo:icon"></texture>`. Use `data-default` on text bindings for missing data.

Unqualified action keys write page variables. Read them as `var:name`. Use `session:name` across the custom navigation chain and `pref:name` across restarts. Session and preference storage use the page namespace. Keys start with an ASCII letter or digit and accept letters, digits, dots, dashes and underscores up to 64 characters. The page and session maps each allow 128 entries and values up to 1024 characters. Preferences hold 512 keys across namespaces and values up to 256 characters. Changes are written after 100 client ticks or on clean shutdown to `config/apricity_screens-preferences.json`. Do not store secrets.

## Java integration

Call on the client thread. Choose a unique namespace. Validate arguments for every pack-callable extension.

```java
Identifier roster = Identifier.parse("demo:roster");
ScreenBindings.register(roster, ScreenBindings.Refresh.EVENT, screen -> new JsonArray());
JsonArray people = new JsonArray();
JsonObject person = new JsonObject();
person.addProperty("name", "River");
people.add(person);
ScreenBindings.publish(roster, people);
PageExtensions.condition(Identifier.parse("demo:can_read"),
    (context, value) -> value.equals("chapter") && context.screen() != null);
PageExtensions.action(Identifier.parse("demo:help"),
    (context, value) -> context.userGesture() && CustomScreens.open(Identifier.parse("demo:help")));
```

Use the classes in `com.iafenvoy.apricityscreens.api`, Gson JSON types and Minecraft's `net.minecraft.resources.Identifier`. Page actions can invoke `demo:help()`. A list can use `<as-list bind="demo:roster" as="person">` with `{{person.name}}`. Add `data-watch="demo:roster"` to the body to request recompilation after publication. Up to 16 comma-separated IDs are watched. Coalesce large edits before publication to avoid repeated document rebuilds.

The same registry accepts JSON primitives for strings, numbers, booleans and image IDs, plus arrays and objects. Refresh policies include PAGE for mount-time values, EVENT for publication or invalidation, TICK for up to 20 samples per second, and SECOND for low-frequency values. Explicit reads query the provider directly. Treat snapshots as read-only.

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

## Form values and palettes

Use `data-bind-value` on an input, select or textarea. While focused, it keeps the user's current edit. Use `data-bind-checked` for checkbox state and `set(name,$checked)` for a boolean change. An ordinary form's `data-change` receives AUI change events unless it has a `data-observe` binding. Use a child fill bar with `data-bind-progress` to drive its CSS width from zero to `max` (default 100). A `title` is a fallback for the existing `data-tooltip` attribute.

~~~html
<input type="checkbox" data-bind-checked="var:compact" data-change="set(compact,$checked)">
<input id="search" data-bind-value="var:query" data-input="set(query,$input)">
<div style="width:120px"><div data-bind-progress="player:health_percent" max="100" style="height:4px;background:#348158"></div></div>
~~~

With `"palette": "example:paper"`, place `--ink: #173943;` inside a CSS rule in `assets/example/apricity_screens/palettes/paper.css`. Put `/* @palette */` inside a page style block. A registered Java palette has priority. Only six-digit color declarations are imported.
