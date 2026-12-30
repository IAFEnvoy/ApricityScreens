# Java package map

The supported extension contracts live in `com.iafenvoy.apricityscreens.api`. Other packages contain implementation classes. Some need public visibility for calls between packages.

| Package | Responsibility |
| --- | --- |
| `api` | Public entry points, registration contracts and registry state. |
| `registry`, `registry.binding`, `registry.adapter` | Vanilla screen IDs, menu data, game and player providers, and native menu adapters. Registration runs from the existing API initializers. |
| `resource` | Pack selection, definitions, compilation and link policy. |
| `client` | Screen routing, page lifetime, input dispatch, diagnostics and Minecraft event bridges. |
| `runtime.action` | Parse, schedule and cancel actions. The host supplies the navigation scheduler. Detached close handlers only run the restricted state operations. |
| `runtime.value` | Resolve bindings and conditions, manage list edits and store preferences. The client event bridge drives persistence. |
| `screen.dom` | Shared attribute conversions. Layout and DOM events belong to ApricityUI. |
| `screen.widget` | Native widget state, focus policy, panel geometry, slot mapping and meters. The host supplies modal, visibility and enabled state through `NativeControls.Access`. |
| `render.page` | Page effects, icons and Minecraft previews. |
| `mixin` | Minecraft integration points. |

## Tracing a field

For `data-click`, follow input dispatch in `PageInput`, event handling in `PageRuntime` and scheduling in `ActionQueue`. For `data-action`, follow `NativeControls` into the original widget. Keep native interaction and declarative events separate.

For a built-in value, start with `ClientValues` or `PlayerBindings`. Register through `ScreenBindings` and select a refresh policy there. Check expression and condition behavior in `ValueChecks`. Add field names to both language versions of the website reference.

Run `gradlew runtimeChecks pageChecks build` for headless verification. Input policy tests live alongside the widget package in the test-mod source set. See [input verification](input.md) for client-only checks.
