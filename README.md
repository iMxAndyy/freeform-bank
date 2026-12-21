# Freeform Bank

A RuneLite plugin that lets you lay out each of your vanilla bank tabs freely: items can go on any square, with gaps.

- Works on your real bank tabs (1-9). Items are only moved on screen, so withdrawing, placeholders and dragging
  items onto other tabs all work as normal. The game's own order isn't changed.
- Drag items within a tab to rearrange the freeform layout (follows the bank's Swap / Insert setting).
- Items newly added to a tab go in the first free square, so nothing else moves, and are highlighted until you
  move them.
- **Group boxes**: hold **Ctrl** and drag over the bank to draw boxes around groups of items. Drawing over
  a box grows it; drawing inside a box cuts squares out of it. Hold Ctrl and right-click a box to name it, recolour
  it, change its border style, delete it, or put an image behind it: put the image in
  `.runelite/plugin-data/freeform-bank` and type its file name. Hold Ctrl and drag a box's name to move it anywhere
  inside the box.
- **Duplicate items**: right-click an item and choose Duplicate-item to show it on another square too. Drag a copy
  onto another tab's button (or into another tab's section in the combined view) to show the item in that tab as
  well, without moving the real item. Every copy is the same bank item, so withdrawing from any of them withdraws it.
- **Bank fillers** are hidden in freeform, since freeform layouts have real gaps; a setting shows them instead,
  each on its own square.
- Layouts and boxes are saved per account, follow their tab if you move tabs around, and are written to disk
  about a second after each change.
- The **All items tab** setting chooses how the all-items view works: *Normal* (the game's own view), *Separate
  tab* (only the items not in any tab, laid out freely), or *Combined view* (those items, then every tab's freeform
  layout below them, with a labelled divider between each). In the combined view, dropping an item anywhere in
  another tab's section moves it to that tab, onto the square it was dropped on.
- The small grid button beside the bank's close button switches between the freeform layout (button pressed in)
  and the game's own order. Right-click it to reset the open tab's layout.

## Bugs and suggestions

Found a problem or have an idea? Open an issue at https://github.com/iMxAndyy/freeform-bank/issues

## Running it

```
./gradlew run
```

Then log in following https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts
