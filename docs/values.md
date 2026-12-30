# Page values and conditions

The same keys work in `data-bind` and requirements. Reads are local. A missing value normally renders as empty text, so give optional fields a `data-default`. The examples use single-quoted HTML attributes to keep JSON readable.

~~~html
<span data-bind="player:health_percent" data-default="—"></span>
<span data-bind='{"op":"concat","args":["HP ",{"bind":"player:health"}]}' data-if="player:exists"></span>
<button data-click='compute(next,{"op":"add","args":[{"bind":"var:page"},1]})'>Next</button>
~~~

Initialize `page` before the last example. Use `add(page,1)` to increment in place with a missing value treated as zero.

## Keys

Each row lists the prefix once. For example, read `game:version` and `world:hour`.

| Prefix | Fields |
| --- | --- |
| `game:` | `version loader loader_version mods mod_list packs pack_ids language fps scale width height fullscreen focused paused` |
| `memory:` | `used max percent` for JVM heap usage in MiB or integer percent |
| `clock:` | `year month day hour hour12 minute second unix_ms` for the local calendar or Unix milliseconds |
| `world:` | `exists singleplayer multiplayer server hardcore difficulty dimension dimension_name time daytime hour hour12 minute raining thundering clear snowing` |
| `player:` | `exists name avatar mode level hunger health position biome biome_name x y z direction hotbar max_health health_percent absorption saturation hunger_percent armor armor_percent experience experience_percent oxygen max_oxygen oxygen_percent sprinting sneaking swimming gliding using_item effect_count effects` |
| `screen:` | `id current title menu_title width height parent page tab rule loading` |

`game:width` and `height` are window dimensions. `screen:width` and `height` use GUI units. `screen:id` is a custom screen ID or the current native class name. `current` and `parent` report class names. `page` is the HTML page ID. `rule` reports the winning foreground rule only on a mounted page. It cannot decide its own entry. `screen:loading` is the integer server progress percentage on `LevelLoadingScreen` when available. Other screens including `ProgressScreen` have no such reading.

`world:time` uses the overworld clock. `daytime` and hour/minute use the default clock of the current level. Hour and minute strings are zero padded. `snowing` checks precipitation at the player. Translated biome and dimension names fall back to IDs. The player name can come from the local profile outside a world. Position components are block coordinates. The hotbar index starts at zero. Percentages clamp to 0–100. Armor uses 20 as its reference and experience percent measures progress within the current level.

| Key | Meaning |
| --- | --- |
| `keybind:key.jump` | Translated key currently assigned to a named mapping |
| `local:menu.singleplayer` | Existing translation by lower-case resource-compatible key |
| `mod:loaded/neoforge` | Whether a mod ID is loaded |
| `mod:name/neoforge` | Replace `name` with `id version description authors homepage icon` for metadata when supplied. The icon field holds metadata, not a file loader. |
| `effect:minecraft/speed` | Active effect by namespace and path |
| `inventory:count` or `inventory:count/minecraft/apple` | Sum of stack counts across player inventory slots, optionally filtered by item |
| `slot:selected/id` | Replace `selected` with `offhand`, `hovered` (container), `carried` (cursor) or a zero-based player inventory index. Fields are `present count id name max damage remaining percent`. The last four require durability. |
| `slot:0/tag/minecraft/swords` | Check item tag membership for a stack |
| `tag:item/minecraft/diamond/in/c/gems` | Check a registry entry against a tag. Use `block` instead of `item` for blocks. The first `/in/` separates entry and tag. |
| `mouse:x` / `mouse:y` | GUI coordinates from the mounted document |
| `hover:card` / `focus:card` / `enabled:card` / `visible:card` | State by DOM ID. `hover:*` detects a hit below the page root/body and `hover:button` includes native widgets. |
| `input:search` | Mounted input, textarea or select value. Password fields and native edit boxes are excluded. |
| `native:active/#0` | Native widget by zero-based widget index or native control key. Fields are `active label focus hover`. |
| `element:width/card` | DOM geometry by ID. Fields are `x y width height scroll_x scroll_y content_width content_height percent_x percent_y` in document units. |
| `scroll:credits` / `bottom:credits` | Tracked scroll progress from 0 to 1 or whether the end was reached |

`game:packs` is display text. `game:pack_ids` is an array. `game:mod_list` holds metadata objects. `player:effects` lists IDs in reverse natural effect order. Use an expression to read an array or object as text. `empty:demo:rows` checks for a missing provider result or an empty provider array.

## Conditions

Use compact comparisons such as `player:health_percent<25`, `!world:exists` or `screen:rule=demo:menu`. Equality defaults to exact text. Compact inequalities compare finite numbers. Compact truth excludes the empty string, `false` and `0`.

~~~html
<span data-if='{"type":"list","bind":"game:pack_ids","op":"contains","value":"file/demo.zip"}'>Demo</span>
<span data-if='{"bind":"var:score","type":"number","op":">=","value_bind":"var:goal","default":0}'>Done</span>
<span data-if='{"bind":{"op":"size","args":[{"bind":"list:team"}]},"value":2}'>Pair</span>
~~~

JSON supports `and` / `or` arrays, `not`, `{"mod":"neoforge","range":"[26,)"}` and registered `{"test":"demo:ready","value":"argument"}`. A comparison takes `bind`, an optional `default` for empty left values, `op` (default `=`), and `value` or a scalar `value_bind`. `string` supports `= == != contains starts_with ends_with truthy` and numeric inequalities. `number` compares finite numeric values using `= == != < <= > >=`. `boolean` expects true or false, ignoring case. `list` uses `contains` with `value` and matches a whole scalar item by text. Limit condition text to 4,096 characters, nesting to 12 and each logical array to 32 operands.

## Expressions

Use `{"bind":"key"}` to read a value, and `{"op":"name","args":[...]}` to transform it. Strings in `args` are literals. Results are never reinterpreted as expressions. Use nested `get` operations on structured providers or page lists for JSON queries.

| Operations | Arguments |
| --- | --- |
| `get field` | Array and zero-based index, or object and exact key |
| `size` | Array, object or text (Unicode code points) |
| `index_of contains` | Text and substring, or array and scalar. An optional third boolean makes array matching case insensitive. Missing indices return −1. `list_contains` requires an array. |
| `join concat` | Array and separator for `join`, multiple text arguments for `concat` |
| `trim lower upper local` | One string. `local` resolves a translation key. |
| `substring truncate` | Text, start and optional exclusive end for `substring`. Text and maximum length for `truncate`. Indices count code points. |
| `default` | Value and fallback for null or empty scalar |
| `add subtract multiply divide mod min max` | Two numbers |
| `round decimal` | One number for rounding to an integer. Number and 0–10 places for fixed decimal output with half-up rounding. |

Expressions are cached per page. Limits are 4,096 characters for source and scalar output, 12 JSON levels, 128 evaluated nodes and 32 arguments per operation. Array search and joining accept up to 256 entries. Numeric calculation rejects nonfinite inputs, division by zero and magnitudes over 10¹². Invalid expressions render empty and failed calculations leave previous variables intact.

## Actions and lists

`set(score,2)` writes a literal. Use `compute(score,{"op":"max","args":[0,{"bind":"var:score"}]})` for calculated assignments. `toggle`, `add`, `subtract`, `multiply`, `divide` and `unset` support the same scalar scopes. Bare keys default to `var:`. `session:` and `pref:` are namespaced by the page. Keys start with a letter or digit and allow letters, digits, dots, underscores and hyphens up to 64 ASCII characters. Page and session maps allow 128 entries each including internal state. Scalars allow 1,024 characters. Preferences allow 512 entries, 128 characters including the namespace per key, and 256 per value. Writes are batched over 100 client ticks.

~~~html
<body data-watch-list="team">
  <button data-click='list_set(team,["Alice","Bob"])'>Initialize</button>
  <button data-click='list_insert(team,0,"Ada")'>Insert</button>
  <button data-click='list_replace(team,0,"Sam")'>Replace</button>
  <button data-click="list_remove(team,0)">Remove</button>
  <button data-click="list_clear(team)">Clear</button>
  <span data-bind='{"op":"join","args":[{"bind":"list:team"},", "]}'></span>
</body>
~~~

Use `<as-list bind="list:team">` for templated rows. Keep the watch key identical to the action key. List actions operate on page-local JSON arrays, independent of scalar variables. Inserts allow the end index. Invalid indices or invalid JSON reject the entire mutation. Each list allows 256 entries and 8,192 serialized characters. Individual action arguments are limited to 2,048 characters. Use paged resource data or Java providers for larger sources.

## Java integration and checks

~~~java
Identifier rows = Identifier.parse("demo:rows");
ScreenBindings.register(rows, ScreenBindings.Refresh.EVENT, screen -> model.snapshot(screen));
// After changing the model on the client thread:
ScreenBindings.invalidate(rows);
~~~

Return a read-only Gson `JsonElement`. Invalidation retains the callback and refreshes just that ID on the next mounted page update. `publish(rows, snapshot)` replaces an EVENT callback with a copied snapshot. `PAGE` caches through the page lifetime, `TICK` for 50 ms and `SECOND` for one second, subject to explicit invalidation. Calendar, memory, key mappings and FPS use second sampling. Inventory, effects, tags and player state use tick sampling. Queries run only when referenced. Detached close actions have no mounted document or live screen.

`ValueChecks` in the test module covers expression and comparison behavior, list rollback and provider invalidation without running Minecraft. Use a client to validate live widget geometry, world state and inventory readings.
