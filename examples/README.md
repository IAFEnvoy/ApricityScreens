# Fieldnotes

This optional resource pack for Apricity Screens 1.0-beta.4 uses an illustrated field journal to demonstrate independent client screens. It targets Minecraft 26.1.2, NeoForge and ApricityUI 1.3.3-fix.1. All names are fictional. Images are original. The player references Minecraft sound events without bundling audio.

## Install

Copy the [Fieldnotes folder](Fieldnotes) to the client’s `resourcepacks` directory, or install `Fieldnotes-1.0-beta.4.zip` there. Enable one copy above competing title themes. Disable it to restore the original menu. Use `F3+T` after editing an unpacked copy.

For a fresh archive on Windows, run this command from the repository root after creating `build/distributions`. Keep `pack.mcmeta` at the ZIP root.

```powershell
Compress-Archive -Path examples/Fieldnotes/* -DestinationPath build/distributions/Fieldnotes-1.0-beta.4.zip -Force
```

## Explore the journal

Choose Journal on the title screen or press F6. Open Trail guide, About, then Contributors. Use Back or Escape to return one page at a time.

| ID in the `fieldnotes` namespace | Example |
| --- | --- |
| `index` | F6, link tiles, exit to navigation root |
| `contributors`, `studio` | Nested localized JSON, shared panorama and solid background |
| `guide`, `changes` | Markdown, contents, anchors and tables |
| `about`, `community` | Nested links, copying text and native HTTPS confirmation |
| `mods` | Paged list from a client provider |
| `music` | Play, pause, resume, change or stop a vanilla playlist |
| `gallery` | Item tooltip and an in-world entity preview |
| `settings` | Persistent bookmark and a confirmation dialog |
| `status` | Frame rate, GUI scale and conditional in-world readings |

The title and horizon are rules, not standalone screens. Switch to Simplified Chinese in Minecraft to see the localized components, guide and names of roles.

## Edit the contributor roll

1. Open [the roster](Fieldnotes/assets/fieldnotes/apricity_screens/data/contributors.json) and [its Chinese variant](Fieldnotes/assets/fieldnotes/apricity_screens/data/zh_cn/contributors.json). Append one object to a group’s `members` array. Keep short names and descriptions for narrow layouts.
2. Use a square PNG in `assets/apricityui/apricity/fieldnotes/`. A file named `pine.png` becomes `"avatar": "/fieldnotes/pine.png"`. Omit `website` for a card with no external link.
3. Reload and open Contributors. Hover the list to pause it, or use Pause and Resume. Scroll manually with the wheel or the keyboard. Select Solid to try the alternate background.
4. To customize the layout, edit [people.html](Fieldnotes/assets/fieldnotes/apricity_screens/components/people.html) or [paper.css](Fieldnotes/assets/fieldnotes/apricity_screens/styles/paper.css). Lists show 32 rows per page by default. Paginate before increasing the roster beyond this size.

See the [author guide](../docs/screens.md) for component parameters, action syntax and extension APIs.

The community page uses an HTTPS anchor and the vanilla confirmation dialog. Open Preferences to try a native options link, toggle the details group and send a local toast. The mod index uses a clamped pager. The list controls come after the rows so both buttons can read the pager state.
