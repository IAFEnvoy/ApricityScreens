# Screen navigation and visits

Use a user activation such as a click or Enter to navigate.

```html
<button data-click='[{"action":"open_screen","value":"fieldnotes:contributors,section=art","on_error":"continue"},{"action":"set","value":"unavailable,true"}]'>Credits</button>
<button data-click="back()">Back</button>
<button data-click="root()">Leave this stack</button>
```

The failure branch sets `var:unavailable` only if the source document is still active. Navigation waits for the client tick. A full queue (32 pending calls), missing target, rejected condition, cyclic destination or denied transition stops the sequence by default. A successful screen change ends the source sequence. Animated back and root accept the request when the exit starts. A successful targeted `refresh(id)` can continue in the same document. `open_url` only hands an HTTPS destination to vanilla confirmation. It does not report the user's eventual decision. Delays lose activation and cannot open screens, URLs or write the clipboard.

## Destinations

The main built-in Minecraft destinations are `minecraft:options`, `minecraft:language`, `minecraft:accessibility`, `minecraft:sound`, `minecraft:worlds` and `minecraft:multiplayer`. The last two require a non-demo menu outside a world. Multiplayer checks Minecraft account permissions and respects the multiplayer warning preference. Java factories and pack screens can override IDs. Prefer a unique namespace. A custom screen can pass at most 128 parameters per map, with keys up to 64 characters and values up to 2048 characters. Keys starting with `__` are reserved. The inline form accepts 32 comma-separated key/value pairs. Use the Java map overload for values containing commas.

Apricity tracks up to 16 consecutive controlled destinations. It rejects repeated IDs and attempts to navigate into a live ancestor. Native children opened through the router receive the current screen as parent. Navigation initiated separately by other mods or vanilla code may start a fresh visit. `back()` and `root()` on resource screens restore the previous screen and the origin respectively. Use Shift+Escape for emergency root return.

## Lifecycle

```java
AutoCloseable subscription = CustomScreens.onVisit((page, phase) ->
        System.out.println(page + " " + phase));
// Close the subscription when the owning integration unloads.
subscription.close();
```

`CustomScreens.listen` tracks document attachment and disposal. `onVisit` tracks foreground page IDs with ENTER, SUSPEND, RESUME and EXIT. A rebuild or controlled child suspends the current visit. Returning restores local variables, named inputs, focus and scroll state where matching elements still exist. `data-open` runs once per visit and `data-loaded` once per document after loading. Each detach cancels delayed actions, retires document input handlers and releases its audio owner.

`data-close` runs on final exit. If a suspended page is skipped by root navigation or invalidated by reload, only immediate variable and list mutations can run. Conditions should use retained values because no live DOM, parent or screen is available. No delayed continuation survives disposal. Resource reload invalidates old definitions and drops pending transitions. A world change clears the visit stack.

Run `gradlew runtimeChecks` for queue and detached-exit checks with a simulated action target. Validate actual menu transitions, keyboard focus and screen cancellation in an isolated client separately.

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
