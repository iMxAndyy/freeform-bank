# Freeform Bank

A RuneLite plugin that lets you lay out each of your bank tabs freely: put items on any square, leave gaps, draw
named boxes around groups of items, and show the same item in more than one place.

Your real bank is never rearranged. Items are only moved on screen, so withdrawing, depositing, placeholders and
moving items between tabs all work as normal, and if you turn the plugin off your bank looks exactly as it did.

## Getting started

1. Install **Freeform Bank** from the Plugin Hub.
2. Open your bank. A small square button with a grid icon appears just left of the bank's close (X) button.
3. Click it to turn freeform on (the button looks pressed in). Click it again to go back to the game's own view.

The first time you open a tab in freeform, its items are laid out in the game's order. From then on, the layout is
yours. The bank's title shows "(freeform)" while a tab is in the freeform view.

## Arranging items

- **Move an item**: drag it to any square, including empty ones and the spare row below the last item. This follows
  the bank's own **Swap** / **Insert** setting (the buttons at the bottom of the bank):
  - *Swap* exchanges the two squares.
  - *Insert* puts the item on the square and shuffles the items in between along by one, stopping at the first gap,
    so the rest of your layout stays put.
- **Move an item to another tab**: drag it onto that tab's button at the top of the bank, as usual. This really moves
  it to that tab.
- **New items**: anything newly added to a tab goes in the first free square that isn't inside a box (or after the
  last item), so nothing else moves and items only join a box when you put them there. It's outlined
  until you move it, or until you leave the tab or close the bank.
- **Start a tab again**: right-click the grid button and choose **Reset tab layout**, then confirm. The tab's layout goes
  back to the game's order. Its boxes and background stay.
- **Searching the bank** shows the game's normal search results; freeform comes back when you clear the search.

## Group boxes

Boxes are drawn around groups of squares to mark them out. Everything about boxes is done while holding **Ctrl**.
While Ctrl is held over the bank, a hint along the bottom reminds you what you can do, and clicks don't withdraw items.

- **Draw a box**: hold Ctrl and drag across the squares you want inside it.
- **Grow a box**: draw a new box that overlaps it. The two join into one box, which can be L-shaped or any other
  shape made of squares.
- **Cut squares out of a box**: draw entirely inside an existing box (the outline turns red). Those squares are
  removed from it. If that splits the box in two, the smaller piece is removed, so a box is always one piece.
- **Box options**: hold Ctrl and right-click a box:
  - **Name box** / **Rename box**: type a name (up to 30 characters).
  - **Remove name**.
  - **Change colour**: pick a colour. The colour's opacity slider fades the whole border.
  - **Border style**: Rope, Chain, Wooden frame, Stone, Gilded or Simple line. Textured borders are gently tinted with
    the box's colour.
  - **Set background image** / **Remove background image** (see below).
  - **Delete box**.
- **Move a box's name**: names start in the box's top-left square. Hold Ctrl and drag the name anywhere inside the
  box, for example so it doesn't cover an item. Long names are shortened to fit the box.

### Background images

1. Put an image (.png, .jpg, .gif or .bmp) in the folder `.runelite/plugin-data/freeform-bank` in your user folder.
   The plugin creates this folder the first time it runs.
2. Hold Ctrl, right-click a box and choose **Set background image**.
3. Type the image's file name. You can leave off the extension (`teleports` finds `teleports.png`).

The image is shown behind the box's items. How it fits the box and how see-through it is are set in the plugin's
settings (**Box image fit** and **Box image opacity**). Large images are scaled down to 512 pixels on their longest
side.

**Animated GIFs** play in their box. Because every frame is kept in memory, they're scaled down to 256 pixels on their
longest side, and very long animations keep up to 60 frames spread evenly through them (still playing at the same
overall speed). GIFs over 20 MB aren't loaded.

## Tab backgrounds

You can also put an image behind a whole tab, under its boxes:

1. Put the image in the same folder as box images (see above).
2. Open the tab in freeform, right-click the grid button and choose **Set tab background**, then type the file name.

The image is fitted to the tab's squares (8 across, and as many rows down as the tab uses), and scrolls with them, so
you can design artwork around your layout: one square is 48×36 pixels, so an 11-row tab is 384×396. It uses the same
**Box image fit** and **Box image opacity** settings as box images, and animated GIFs work too. **Remove tab
background** on the same menu takes it away. In the combined all-items view, each tab's section shows its own
background; open the tab itself to set or change it.

## Duplicate items

You can show the same item on more than one square, or in more than one tab. Every copy is the same bank item:
withdrawing from any of them withdraws the real item, and they all show its real quantity.

- **Make a copy**: right-click an item and choose **Duplicate-item**. The copy appears in the next free square after
  the item. Drag it wherever you like.
- **Tell copies apart**: copies have a small chain-link icon in their top-right corner, and their right-click options
  end in "(copy)". The real item has neither.
- **Show an item in another tab too**: drag a copy onto another tab's button (or, in the all-items combined view,
  into another tab's section). Only the copy moves; the real item stays where it is in your bank.
- **Remove a copy**: right-click it and choose **Remove-duplicate**. You can also remove the real item's square this
  way if it has copies, and a copy takes its place as the one shown.
- If the item becomes a placeholder, its copies show the placeholder too. If it changes version (e.g. its charges
  change), its copies change with it. If it leaves the bank entirely, its copies go as well. If you move the real item
  to another tab, its copies stay where they are.
- To stop **Duplicate-item** appearing in menus, turn off **Duplicate items** in the settings. Copies you've already
  made stay.

## The all-items tab

The **All items tab** setting chooses what happens when you open the bank's all-items tab (the leftmost tab):

- **Normal**: the game's own all-items view, without freeform.
- **Separate tab** (the default): only the items that aren't in any of your numbered tabs, laid out freely like any
  other tab.
- **Combined view**: those items, then each numbered tab's own freeform layout below them, with a labelled divider
  above each tab. Each section is the same layout you see when you open that tab, so changes made here show there
  too.
  - Drag within a section to rearrange that tab.
  - Drag an item into another tab's section (onto an item or an empty square) to move it to that tab. It lands on the
    square you dropped it on.
  - Boxes can be drawn in any section. A box drawn in the row just below a section makes that section taller.
  - **Reset tab layout** asks whether to reset just the items not in a tab, or every tab shown.

## Bank fillers

Freeform layouts have real gaps, so bank fillers aren't needed and are hidden by default. To show them, turn on
**Show bank fillers** in the settings. Each filler then gets its own square that you can move like any item. Newly
shown fillers go in the first free squares and are highlighted like new items.

## Settings

| Setting | What it does |
| --- | --- |
| Highlight new items | Outline items newly added to a tab until you move them |
| New item highlight colour | The colour of that outline |
| New group box colour | The colour new boxes are given |
| Box image opacity | How strongly box background images show (0-100%) |
| Box image fit | *Fill (crop edges)* (cover the box, cropping the edges), *Stretch* (to the box's shape) or *Whole image* (fit inside the box) |
| Box border style | The border new boxes get, and boxes not given their own |
| All items tab | *Normal*, *Separate tab* or *Combined view* (see above) |
| Show bank fillers | Show bank fillers in freeform, each on its own square |
| Duplicate items | Offer Duplicate-item when right-clicking an item |

## Saving

Layouts, boxes and copies are saved for each game account separately, and written to disk about a second after each
change. If you move or swap your bank tabs around, their layouts and boxes move with them.

## Bugs and suggestions

Found a problem or have an idea? Open an issue at https://github.com/iMxAndyy/freeform-bank/issues

## Building it yourself

```
./gradlew run
```

Then log in following https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts
