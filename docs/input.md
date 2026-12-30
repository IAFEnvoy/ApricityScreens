# Input and navigation

Use `data-action` to position an existing Minecraft widget. Use `data-click` for a page action. Give them separate nodes so only one interaction owns a gesture. Keep a usable vanilla escape route on replacement title screens.

```html
<button data-action="menu.singleplayer" data-native-state="normal">Singleplayer</button>
<button id="open-help" data-click="popup(help)">Help</button>
<div id="help" data-popup="modal" style="display:none">
  <div data-scroll="guide" style="height:50vh;overflow-y:auto"
       data-threshold="0.8" data-at-scroll="set(read,true)">
    <p>Read the guide here.</p>
    <button id="done" data-click="dismiss()">Done</button>
  </div>
</div>
```

The first button requires an actual title screen widget. A resource screen can use the rest of the example without it.

## Focus

- Positive `tabindex` values come first, in ascending order. Equal values keep document order. Zero and implicit stops follow. Negative values leave the Tab sequence but remain eligible for explicit focus. Shift+Tab moves in reverse.
- Click and activation handlers, bound widgets, buttons, inputs, selects and text areas are implicit stops. Ordinary selectable text stays out of the sequence. Hidden, disabled and zero-size targets are skipped. Use the HTML boolean attribute `disabled` for a permanent restriction. Even `disabled="false"` counts as present. Use `data-enabled` for a runtime condition.
- Enter, keypad Enter and Space use `data-activate`, falling back to `data-click` for the focused action. External links still require a direct gesture and confirmation. Text editing and selection belong to ApricityUI. Native widget activation belongs to Minecraft.
- A modal restricts page actions and traversal to its subtree. Native focus is suspended and restored if the widget remains available. Escape dismisses the top popup. A non-modal panel does not create a focus trap. Style a backdrop in the pack when a visible mask is desired.
- F8 shows the hit chain, element bounds, focused DOM node and nearest available source marker. A disabled element may still be inspected.

## Scrolling and return visits

Name each scroll region with a unique `data-scroll` value and provide an overflow style and a bounded size. Keyboard navigation uses the hovered region, then a focused ancestor, then the first available region. Home, End and page keys respect `data-axis="x"`. The arrow keys address their own axes. `scroll_element(id)` reveals a node through nested named regions. `scroll_to(guide,0,120)` uses document coordinates.

`data-at-scroll` runs on an upward crossing of `data-threshold` (default 1). The first observed progress initializes the baseline. Scrolling back below the threshold allows another crossing. Manual navigation, wheel input and explicit scrolling suspend automatic scrolling for three seconds. Reduced motion disables auto-scroll.

Returning to a suspended visit restores named region offsets and eligible form values. Give controls stable unique IDs. The page tracks up to 128 form fields excluding password and file inputs and stores values of at most 2,048 UTF-16 code units. A saved DOM focus ID is considered only if no other target has already taken focus. Reset clears saved positions and restores tracked form defaults. Password contents are excluded from visit storage.

## Verification

Run `com.iafenvoy.apricityscreens.screen.widget.InputPolicyChecks` in the test-mod source set for headless ordering, wraparound, scroll threshold, reveal geometry and reversible native state checks. Verify actual widget focus, IME behavior, nested popup dismissal, resizing and clipped clicks in an isolated client before release. A screen writing the same boolean value as a temporary bridge override cannot be distinguished from an unchanged value until its next observable update.
