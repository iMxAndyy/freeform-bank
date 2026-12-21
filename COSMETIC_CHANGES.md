# Cosmetic changes (to do at the end)

Visual polish to tackle together once the features are done.

## Buttons

- [ ] Turn the "Freeform: ON/OFF" text into a proper button that matches the bank's own buttons.
  - Its right-click options (Toggle freeform view, Reset tab layout, Edit group boxes) should stay.
  - Check it doesn't overlap anything at different bank sizes.

## Access to the extra options

- [ ] Decide how to reach "Edit group boxes" and "Reset tab layout".
  - Currently both are hidden in the Freeform button's right-click menu, which is hard to discover.
  - Options: separate buttons on the bank, a small dropdown or panel from the Freeform button, or another way.
  - Edit mode should also be clearly visible while it's on, with an obvious way to leave it.

## Messages when freeform turns itself off

- [ ] Make it clearer why freeform turned off (e.g. after dropping an item on another tab).
  - Note: since the rebuild, dropping an item on another tab works in freeform, so nothing turns freeform off at
    the moment. Keep this in mind if we add something that does.
  - Currently a chat message, which is easy to miss and doesn't look connected to what you just did.
  - Show it on or near the bank instead, close to where the action happened and to the Freeform button.

## Group boxes

- [ ] General restyle of group boxes. Details to be decided: outline, fill, label style and placement.
