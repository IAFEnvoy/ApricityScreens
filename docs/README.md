# Apricity Screens — Theme authoring and testing

Client-side HTML themes for Minecraft 26.1.2 / NeoForge, powered by ApricityUI 1.3.3-fix.1. LGPL-3.0-only. No theme is enabled by the release jar itself.

## Theme rules

Place `assets/example/apricity_screens/rules/home.json` and `assets/example/apricity_screens/pages/home.html` in the same trusted local resource pack. Use F3+T to reload.

```json
{
  "target": "minecraft:title",
  "mode": "replace",
  "page": "example:home",
  "priority": 10,
  "enabled": true,
  "full_override": true
}
```

`full_override` defaults to false. In replace mode, false keeps native title buttons or decorates a native container. True lets HTML position and style title actions, or replaces a supported container panel. Other modes (`background`, `decorate`, `overlay`) keep the native screen; do not combine them with full override. Unsupported full overrides are skipped. Highest priority wins, then pack order, then resource ID. One primary rule per screen. A replacement can additionally opt into a shared panorama.

### Replace the panorama only

Put this rule in `assets/example/apricity_screens/rules/panorama.json`.

```json
{
  "target": "*",
  "mode": "panorama",
  "page": "example:sky",
  "priority": -100
}
```

Create `assets/example/apricity_screens/pages/sky.html` in the same pack.

```html
<!DOCTYPE html>
<html><head><meta name="aui-viewport" content="mode=gui">
<style>
body { margin:0; width:100vw; height:100vh; background-color:#126060; }
.horizon { position:absolute; top:65vh; width:100vw; height:35vh; background-color:#072442; }
</style></head><body><div class="horizon"></div></body></html>
```

The wildcard is specific to panorama mode. The page draws only when the active screen calls vanilla `Screen.extractPanorama`. It replaces the cubemap and its overlay. Native logos, blur, menu shading, controls and input remain intact. Use an opaque full-screen page. Widget bindings are ignored. Leave `full_override` off.

Use `minecraft:title` or an exact screen class name to narrow the target. The low priority lets existing screen themes win. To see this on a screen with its own replace rule, disable that rule or raise the panorama priority above it. A screen that draws its own background without calling the vanilla panorama hook will never display this page.

### Share a live background across replacement screens

Keep the low-priority panorama rule above. Create a separate rule file for each foreground, for example `rules/title.json` and `rules/options.json`.

```json
{
  "target": "minecraft:title",
  "mode": "replace",
  "full_override": true,
  "shared_panorama": true,
  "page": "example:home"
}
```

```json
{
  "target": "net.minecraft.client.gui.screens.options.OptionsScreen",
  "mode": "replace",
  "adapter": "generic",
  "full_override": true,
  "shared_panorama": true,
  "page": "example:settings"
}
```

Keep both foreground bodies transparent. Put scenery and animations in `sky.html`, title actions in `home.html`, and options decorations or widget anchors in `settings.html`. For example, a sized element with `data-action="gui.done"` positions the native Done button. The background owns no controls.

`shared_panorama` defaults to false and applies only to effective replace mode. The foreground must win the normal priority comparison. The router then selects the highest-ranked matching panorama rule. A missing background falls back to the native screen. AUI paints both documents in one submission without native panorama blur between them. Switching directly between replacements using the same panorama rule preserves the background document. Reloading resources, resizing, or leaving that group can reset it.

`config/apricity_screens-client.toml`: `enabled = false` stops all theming. `allowFullOverride = false` skips full override rules; a lower-priority partial rule can still match. Emergency startup flag: `-Dapricity_screens.disabled=true`.

Use self-contained HTML and inline CSS. This version has no JS bridge. Do not load untrusted themes. Use `data-action="menu.options"` on a sized HTML element to bind an existing native title button by translation key. Full title mode hides unmapped controls; supply all entries you need. Invalid geometry or zero usable bindings restores the native screen. Actions, permission checks, input and return navigation remain native. `data-bind` providers include `screen:title`, `container:slots`, `furnace:progress`. Container `body` attributes `data-panel`, `data-slot`, `data-track`, `data-progress`, `data-fuel` accept `#RRGGBB` or `#AARRGGBB`. Minecraft still handles items, tooltips, input and networking.

Targets: `minecraft:title`, `minecraft:inventory`, `minecraft:furnace`, `minecraft:container`, `minecraft:pause`, `minecraft:level_loading`, exact class names, or aliases registered via ScreenBindings. Startup LoadingOverlay is not a Screen and is not handled by this version.

## Fixtures

See [test themes](../src/test-mod/resources/assets/apricity_screens_test/apricity_screens). `gradlew runTestClient` starts an isolated manual client. Open the screens manually to inspect the example themes. Fixtures are excluded from the release jar.

## Native slot layout

For `mode: replace` + `full_override: true` on a supported container, use the following **inside the body** of a `mode=gui` AUI page. Example for the furnace:

```html
<body data-slot-origin="panel">
  <slot index="0" style="position:absolute;left:44px;top:17px;width:16px;height:16px"></slot>
  <slot-grid start="3" count="27" columns="9" pitch-x="18" pitch-y="18"
             style="position:absolute;left:8px;top:84px;width:16px;height:16px"></slot-grid>
</body>
```

Use `body { margin:0 }` and `slot, slot-grid { display:block }`. Marker top-left anchors the first slot. With `data-slot-origin="panel"` coordinates are offsets from the current panel; place markers outside the panel element to avoid double offsets. Otherwise positions are measured from the GUI viewport. Slot pitch is in Minecraft GUI units (default 18), not physical pixels. Item size stays 16. The marker is a layout guide, not a second clickable inventory. Slots use **menu indices**, not player inventory indices. Grids advance left to right, then down. Do not use AUI repeat or give the same slot multiple markers.

| Menu | Special slots | Storage | Hotbar |
|---|---|---|---|
| Survival inventory | result 0, crafting 1–4, armor 5–8, offhand 45 | 9–35 | 36–44 |
| Furnace | input 0, fuel 1, output 2 | 3–29 | 30–38 |

Unmapped slots keep their native coordinates. Avoid recipe buttons, text and progress bars. Mapped slots must fit in the active panel and respect the 18-unit hit area. Invalid or overlapping layouts fall back to the native screen until resource reload. No slot IDs, item contents or server layouts are changed. The example themes move the hotbar above storage. Closing, suspending or disabling the theme restores the original positions.


## Container themes

Use `minecraft:` followed by one of these target names for full replacement:

| Target | Native interaction retained |
| --- | --- |
| `inventory` | Survival slots and crafting. Opening the recipe book restores the native view until closed. |
| `furnace`, `smoker`, `blast_furnace` | Input, fuel, output and recipe book |
| `chest`, `barrel`, `storage` | Shared row-based ContainerScreen; use `storage` for both. A renamed barrel may lack the `container.barrel` translation key and match `chest`. |
| `shulker_box` | Native insertion rules |
| `anvil` | Rename field (`data-action="edit"`), cost and result |
| `brewing_stand` | Bottle, ingredient and fuel slots |
| `enchanting_table` | Three native choice hit areas at panel offset (60, 14 + 19 × row); reserve 108 × 57 GUI units. |

Example: [working furnace page](../src/test-mod/resources/assets/apricity_screens_test/apricity_screens/pages/furnace.html). A sized `data-container="true"` element defines panel position, dimensions and CSS background. Without it, native bounds and `data-panel` are used. Set `data-labels="html"` on the body to replace basic labels. Place `data-bind="screen:title"` and `data-bind="container:inventory"` inside the panel. Additional fields: `container:slots`, `container:rows`, `anvil:cost`, `brewing:ticks`, `brewing:fuel`, `furnace:progress`. Text bindings refresh at most ten times per second.

Set `data-slot` and `data-border` on the body, then override either on individual slots or grids. A sized element with `data-meter="furnace:progress"`, `furnace:fuel`, `brewing:progress` or `brewing:fuel` positions the corresponding live bar. Use `data-track` and `data-fill` for colors and `data-direction="up"` for vertical fill (default: right).

## Finding native controls

Press **F8** in a screen to inspect the active rule, screen class, slot indices (yellow) and widget numbers (blue). Hover for coordinates and binding keys. Use `data-action` with a translation key, `edit`, `image` or a zero-based widget number like `#0`. Numbered mappings take precedence. Prefer translation keys where possible: modded widget order can change. Unmapped container widgets follow the panel. Test at multiple GUI scales; F3+T retries rejected themes.

## Third-party screens

Use F8 to identify the concrete screen class and active adapter. A resource pack can target a class without linking against the mod:

```json
{
  "target": "com.example.machine.client.MachineScreen",
  "mode": "replace",
  "full_override": true,
  "adapter": "apricity_screens:container",
  "page": "example:machine"
}
```

- `auto` (default) selects an adapter registered for the exact class. An explicit class name or exact `ScreenBindings.target` alias also opts into generic handling if no dedicated adapter exists. A broad `minecraft:container` rule does not implicitly opt unknown screens in.
- `generic` chooses by screen type. `apricity_screens:screen` requires a non-container; HTML replaces the background and custom screen drawing, while the native renderables and input tree remain. Position widgets with `data-action`. Only the title adapter hides unmapped buttons.
- `apricity_screens:container` requires `AbstractContainerScreen`. The theme replaces the background but keeps native content extraction, including custom foreground drawing. `data-labels="html"` suppresses the standard label call even for subclass overrides. Anvils keep their cost line. A menu that replaces or reorders slots falls back to native layout.
- An explicit adapter ID must exist and match the screen type. Otherwise the rule is skipped. A custom hit-test, nonstandard rendering path or dynamic menu may need a dedicated integration; use `decorate` when unsure. LoadingOverlay is not replaced.

Register client adapters on the client thread before opening the screen. Callbacks draw after the HTML and before native contents. Do not retain the screen or frame objects. For example, given a container with a normalized energy getter:

```java
ScreenBindings.target(Identifier.parse("example:machine"), MachineScreen.class);
ScreenAdapters.register(Identifier.parse("example:energy"), MachineScreen.class,
    (screen, graphics, mouseX, mouseY, tick, meters) ->
        meters.bar("example:energy", screen.getMenu().energyFraction(),
            screen.getLeftPos() + 12, screen.getTopPos() + 10, 6, 48, true));
```

A matching `data-meter="example:energy"` element overrides that bar's default rectangle and colors. Meter drawing is container-only. The first registration for a class is selected automatically; additional adapters need an explicit ID. `ScreenBindings.text` supplies extra `data-bind` values.

### Startup page handoff

Set `fadeStartupOverlay = true` in `config/apricity_screens-client.toml` to fade a visible AUI startup texture over the next screen during the last half-second of the vanilla loading transition. This option defaults to false. It also applies to resource reloads. Use `<body data-screen-ready="false">` on the title foreground and start button animations under `body[data-screen-ready="true"]`. Keep mist in the startup page so it fades with the progress indicator.
