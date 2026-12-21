# Freeform Bank

A RuneLite plugin that lets you lay out each of your vanilla bank tabs freely: items can go on any square, with gaps.

- Works on your real bank tabs (1-9). Items are only moved on screen, so withdrawing, placeholders and dragging
  items onto other tabs all work as normal. The game's own order isn't changed.
- Drag items within a tab to rearrange the freeform layout (follows the bank's Swap / Insert setting).
- Items newly added to a tab appear in an **Unsorted** row at the top. Once that row is empty it's removed and
  everything moves back up.
- **Group boxes**: right-click the Freeform button and choose *Edit group boxes*, then drag to draw labelled boxes
  around groups of items. Drawing over a box grows it; drawing inside a box cuts squares out of it.
- Layouts and boxes are saved per account, follow their tab if you move tabs around, and are written to disk
  about a second after each change.
- The **Freeform: ON/OFF** button on the bank switches between the freeform layout and the game's own order.

## Running it

```
./gradlew run
```

Then log in following https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts
