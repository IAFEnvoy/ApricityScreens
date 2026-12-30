# Apricity Screens 1.0-beta.4

Minecraft 26.1.2 · NeoForge 26.1.2.130 · Java 25 · ApricityUI 1.3.3-fix.1

- Use HTML anchors for confirmed HTTPS links, local sections and registered screens.
- Preserve page visits across controlled child screens. Stop failed navigation sequences unless a fallback is requested.
- Bind inventory, weather, effects, time and widget state. Transform values with bounded JSON expressions, edit local lists and page through filtered results.
- Scope modal input and native widget state. Preview the active page with Ctrl+F8 in developer mode.

## Screens and navigation

- Define independent screens in `assets/<namespace>/apricity_screens/screens/`. Choose a translated title, page, background, palette, parameters, entry requirements, escape behavior and pause policy.
- Open a page from a themed menu, a function key or Java. Return to a parent or leave the custom chain with Shift+Esc. Repeated ancestors are rejected and depth is limited to 16.
- Keep local variables, named scroll regions and bounded form values with IDs across remounts. Use session variables for navigation and client preferences for longer-lived values.
- Open modal dialogs and non-modal panels. Add keyboard activation, draggable panels and hover tooltips.

## Authoring

- Compose HTML with local stylesheets, templates, components, named parameters and slots across namespaces. Resolve localized variants with Minecraft resource priority.
- Render nested JSON lists with search, sort, grouping, filtering, empty states and pagination. Pages show 32 rows by default and allow up to 128 per list and 512 rendered rows overall.
- Render local Markdown with headings, anchors, tables, lists, images and an optional contents list.
- Use structured action sequences, requirements, delays, cancellation and error policies. Native controls still use `data-action`.
- Add reactive bindings for game, world, player, mod metadata and navigation state. Select tick, second, page or event-based refresh policies.
- Control scrolling, transitions, slideshows, parallax, splash text, avatars, mod icons, display items and living entity previews. Reduce motion through the client config.
- Control local sound events and music playlists with per-page ownership, shared handoff, fades, volume and transport actions.

## Integrations and diagnostics

- Added `CustomScreens` and `PageExtensions`. Extended `ScreenBindings` with JSON values, invalidation and snapshot publication. Kept existing targets, styles and adapter entry points.
- Includes scoped native widget styling and loading progress hooks from the existing working tree.
- Expanded F8 with source, navigation, composition, hit, focus, action, condition, binding, scroll, load and animation details. Developer mode preflights custom pages without a live screen.
- Added standalone compiler and runtime checks, API Javadoc, source archive and the optional Fieldnotes pack.

## Compatibility and limitations

Existing packs can keep their rule, button and slot mappings. Check duplicate IDs, passive markup and local resource paths before upgrading. Active content and unsafe resource references are rejected. External links require an explicit gesture, HTTPS and Minecraft confirmation. Delayed actions lose gesture privileges.

Open the journal after closing inventory or container screens. Item previews use local flat sprites when the game has no bound world components. Models need a live client world. See the [author guide](docs/screens.md) and [runtime reference](docs/runtime.md) for limits.

This build is a candidate. Client testing stopped at the desktop isolation guard during legacy regression. The final package has not completed release acceptance.
