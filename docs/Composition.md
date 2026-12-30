# Pack composition, data and media

The [Fieldnotes example](../examples/Fieldnotes/assets/fieldnotes/apricity_screens) includes two languages, a reusable sheet template, contributors, a mod index and Markdown documents. Use a normal local Minecraft resource pack. All paths below are relative to `assets/<namespace>/apricity_screens/` unless stated otherwise.

## Resolve files

| Declaration | Resource for `src="example:guide"` | Use |
| --- | --- | --- |
| Screen definition | `screens/guide.json` | Refer to `"page": "example:guide"` |
| HTML document | `pages/guide.html` | Put directives inside a complete document |
| `<as-style src="example:guide"/>` | `styles/guide.css` | Insert one shared stylesheet per document |
| `<as-component src="example:guide"/>` | `components/guide.html` | Insert a fragment |
| `<as-template src="example:guide"/>` | `templates/guide.html` | Reuse a shell around content |
| `<as-list src="example:guide">…</as-list>` | `data/guide.json` | Expand rows |
| `<as-markdown src="example:guide"/>` | `documents/guide.md` | Insert a local document |

Write lowercase directive names and quote all attributes. The namespace selects a pack resource domain, so `other:common/footer` can refer to a component shared by several packs. Use Minecraft resource priorities to override individual files. The five directives with `src` check the current language directory first. For example, selecting Simplified Chinese tries `components/zh_cn/guide.html` before `components/guide.html`. Keep a base file for other languages. Server-provided resources are excluded. F3+T clears the file and parsed data cache.

## Compose a page

Save this document in `pages/guide.html`.

```html
<!DOCTYPE html>
<html><head>
<meta name="aui-viewport" content="mode=gui">
<as-style src="example:paper"/>
</head><body>
<as-template src="example:sheet" title="Getting started">
  <as-component src="example:notice" text="Welcome"/>
  <as-markdown src="example:guide" toc="true"/>
</as-template>
</body></html>
```

Save this shell in `templates/sheet.html`. One default slot accepts the caller's children. A nonempty slot body supplies default content. Templates and components share the same parameter rules. A missing include with child content displays those children. A missing required include or a cycle rejects the page.

```html
<div class="header">{{title|Guide}}</div>
<div class="reading" data-scroll="article"><as-slot/></div>
<button data-click="back()">Back</button>
```

Use this CSS in `styles/paper.css`.

```css
body { margin:0; background-color:#182a31; color:#e8ede2; --accent:#dbb97a; }
.header { color:var(--accent); font-size:16px; height:24px; }
.reading { height:70vh; overflow-y:auto; }
.as-link { color:var(--accent); cursor:pointer; }
.as-image { width:64px; height:64px; }
```

Save this component in `components/notice.html`. Each instance receives a unique `{{scope}}` for class and ID attributes. A scoped stylesheet replaces every `:scope` with that instance's class. Use `:scope` on every selector you want to isolate. Selectors without it still apply across the page. Prefer shared, prefixed classes for repeated lists to avoid emitting one style block per row.

```html
<as-style src="example:notice" scoped="true"/>
<div class="{{scope}}" id="{{scope}}-notice">{{text}}</div>
```

Use `:scope { padding:4px; color:var(--accent); }` in `styles/notice.css`. Component parameters shadow inherited page variables. Slot contents retain the caller's scope. A missing or nonprimitive value produces the fallback after `|`, or an empty string. Substitutions escape HTML and run once. Keep substitutions in text or quoted attribute values. Use fixed action names and pass row data as an argument.

## Use JSON or Java data

Save this object in `data/credits.json`.

```json
{
  "groups": [
    {"name": "Design", "members": [
      {"name": "Fern", "role": "Art", "website": "https://example.org/fern"},
      {"name": "Iris", "role": "Layout"}
    ]}
  ]
}
```

Use these directives in a page or component.

```html
<as-list src="example:credits" path="groups" as="group">
  <h2>{{group.name}}</h2>
  <as-list path="group.members" as="person" search="{{query}}" sort="name"
           size="16" page="{{page|0}}">
    <div id="{{scope}}-card">
      <span>{{person.index}}. {{person.name|Anonymous}} / {{person.role}}</span>
      <as-if path="person.website">
        <button data-click="open_url({{person.website}})">Website</button>
      </as-if>
    </div>
    <as-empty>No matches</as-empty>
  </as-list>
</as-list>
```

| Attribute | Behavior |
| --- | --- |
| `src` | Load a strict JSON array or object. Omit `path` for a root array |
| `bind` | Read structured data registered with ScreenBindings, for example `game:mod_list`. Use instead of `src` |
| `path` | Read a dotted field from the selected source or inherited scope |
| `as` | Set the row name, default `item`. `{{item}}` reads a scalar. `{{item.index}}` is zero-based within the page |
| `filter`, `equals` | Match a field's exact text. The default expected text is `true` |
| `search`, `search-by` | Case-insensitive substring search in immediate scalar fields or a specified dotted field |
| `sort`, `order` | Sort by a field, comparing pairs of numbers numerically and strings case-insensitively. Use `desc` to reverse |
| `group` | Group by a dotted field after sorting. Each result has `name` and `members` |
| `page`, `size` | Zero-based page and 1–128 rows per page, default 32. An out-of-range page shows `as-empty` |

An `as-if` reads a path during expansion. Empty text, `false` and `0` are false. Add `equals` for an exact comparison. Use `data-if` for live conditions. Lists and substitutions are snapshots. After changing the page variable or an underlying Java list, refresh the page to see the new snapshot. Fieldnotes' [mod index](../examples/Fieldnotes/assets/fieldnotes/apricity_screens/components/mods.html) uses these two actions in one click.

```html
<button data-click='[{"action":"add","value":"page,1"},{"action":"refresh"}]'>Next</button>
```

JSON files can be up to 4 MiB and 64 levels deep. Other includes can be up to 512 KiB. A single list accepts up to 50,000 source rows. One page can examine 100,000 rows, expand 512 rows across all nested lists and contain 8,192 elements. The expanded markup is limited to 1,048,576 Java characters. Split long lists across pages. Search, sorting and grouping cost more than slicing a cached array. Avoid binding a refresh to every tick.

## Write Markdown

Use `documents/guide.md` and optionally `documents/zh_cn/guide.md`. ApricityUI supplies the bundled Txtmark parser. Pack markup escapes raw HTML and retains an allowlist of formatting elements. Use headings, paragraphs, **bold**, *italic*, lists, block quotes, horizontal rules, inline or fenced code and simple pipe tables. Use an enclosing scrolling region for long documents. Local images use Minecraft PNG IDs and the `.as-image` class. External links use HTTPS and the game's confirmation flow. Unsupported links retain their label. A heading generates a lowercase anchor with punctuation and whitespace converted to hyphens. Duplicates receive numeric suffixes. With several documents on one page, give each directive a distinct `prefix="chapter-one-"`. Internal links include the prefix automatically.

```md
# Welcome

[Jump to supplies](#supplies)

## Supplies

| Item | Quantity |
| --- | --- |
| Torch | 8 |

![Torch](minecraft:textures/item/torch.png)

[More details](https://example.org)
```

Use `.as-markdown`, `.as-heading`, `.as-toc`, `.as-link`, `.as-image` and `.as-table` for styling. The table extension expects simple cells and does not handle escaped pipes or multiline cells. Limit lines to 8,192 characters and tables to 2,048 cells per document.

## Images and motion

Use a `texture` with explicit dimensions for Minecraft texture IDs. Use an `img` path such as `/example/scene.png` for `assets/apricityui/apricity/example/scene.png`. CSS `object-fit:cover` or `contain` on `img` handles intrinsic aspect ratios. To crop a circle, wrap the image in a square element with `overflow:hidden` and a radius half its width.

```html
<img src="/example/scene.png" data-fallback="/example/backup.png"
     data-slides="/example/scene.png,/example/day.png,/example/night.png"
     data-random="true" data-interval="5000" data-fade="250"
     style="width:100vw;height:100vh;object-fit:cover">
<div data-avatar="player" style="width:24px;height:24px;border-radius:12px"></div>
<texture data-mod-icon="neoforge" style="width:24px;height:24px"></texture>
<span data-splashes="A quiet morning|Beyond the ridge"></span>
```

* Slides accept up to 64 comma-separated sources of the same type. Set `data-interval="0"` for a fixed choice. Automatic intervals are clamped to 250–10,000 ms. Fade duration per leg is limited to half the interval. A fade uses the element's opacity transition. On `img`, a load error selects `data-fallback`. On `texture`, the resource manager checks for a missing file.
* The avatar uses the current player's skin or the default skin outside a world. It clips the head and hat layers inside a sized box. Keep the box empty. A page can include 32 avatars.
* `data-mod-icon` reads only a loaded mod's declared PNG logo, up to 512 × 512 and 1 MiB. Up to 32 different logos load per page, one per frame. Set the `texture` element's original `src` for a fallback.
* `data-splashes` chooses one plain text alternative on creation. `data-parallax="6"` offsets a decorative element up to six document pixels per axis. Put it on a wrapper if its children also animate transforms.
* Use ApricityUI CSS keyframes for page and element animation. `data-stagger="60"` on the parent offsets a single existing CSS animation per direct child by 60 ms for each successive child. Use an animation shorthand with duration and no pre-existing delay. Reduced motion disables staggering, parallax, automatic slides and CSS motion on page creation.
* Use CSS `cursor:default`, `pointer`, `text`, `crosshair`, `ew-resize`, `ns-resize` or `nwse-resize`. ApricityUI supports local image cursors with a hotspot, for example `cursor:url("/example/hand.png") 4 2`. Buttons and actions without an explicit cursor default to a pointer. Drag handles use a pointer because this ApricityUI version lacks a dedicated grab shape.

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
