# Apricity Screens

Apricity Screens lets resource packs change how Minecraft menus and containers are laid out, not just how they look.
A theme can move the hotbar above your inventory, turn the furnace arrow into a progress bar, or give a modded machine
the same look as your vanilla crafting screens.

**Apricity Screens is a client-side framework powered by ApricityUI.** It doesn’t include a theme. Screens without a
matching resource pack keep their usual appearance.

## What can a theme change?

- **Main menu:** Arrange the buttons in a side panel while keeping the original menu actions.
- **Inventory and storage:** Resize panels, move slots, and use different colors and borders to distinguish the hotbar
  from the rest of your inventory.
- **Furnaces and brewing stands:** Show smelting progress as a percentage or use a vertical gauge for remaining fuel.
- **Anvils and enchanting tables:** Give the rename field and enchantment choices a new look while keeping the game’s
  level costs and requirements.

## Vanilla and modded screens

Apricity Screens has built-in support for the title screen, survival inventory, chests, barrels, shulker boxes,
furnaces, blast furnaces, smokers, brewing stands, anvils, and enchanting tables.

Themes can also target **menus and containers from other mods**. For example, a theme can move a machine’s input and
output slots while leaving the machine in charge of processing items. Mods that draw their own controls or handle
clicks independently may need a dedicated adapter. In those cases, a theme can add a background or decoration without
replacing the whole interface.

## Same items, same rules

Moving a slot changes where you click, not what it holds. Minecraft and the original mod still handle item transfers,
tooltips, and server synchronization. Open the recipe book to temporarily return to the vanilla layout, then close it
to bring your theme back.

Switching between fullscreen and windowed mode recalculates the layout for the new window size. If you prefer the
original controls, you can turn off full replacements while keeping lighter decorations, or disable theming entirely.
