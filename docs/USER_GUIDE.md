# RollNote — User Guide

*For the person using the program. Written to be read aloud, no technical words needed.*

---

## What is it?

RollNote opens **MIDI music files** (`.mid`) and shows the music as a **piano
roll** — a long paper roll, like a player-piano roll:

- Time runs **downward** (like a waterfall).
- Music notes are the **black bars** on the roll.
- The roll is white paper with thin green lines, like the familiar original
  program — if you have used **Rollook** before, this feels exactly the same.

RollNote is a new, modern version of the old Rollook program by Johan
Liljencrants. Its look and how you work are the same, so it is easy to switch.

---

## Opening your music

1. Start the program: double-click **RollNote.exe** (or `bin/RollNote`).
2. Menu **File → Open…** at the very top left.
3. Choose your `.mid` file and press **Open**.

Your music appears on the roll. A file name and track note count show at the
bottom-left.

---

## The screen, top to bottom

| Where | What it is |
|-------|-----------|
| **File / Edit / Tools / Help** | The menus at the top |
| **Seq / Chan rows + Active row** | Sequence (top) and channel (bottom) squares, both visible. The **Active row** box holds the Sequence/Channel buttons — they choose which row you are working on, shown pale green; **click a square** to switch that sequence or channel on, off, or selected (see below) |
| **Left column** | The working buttons: T res, P Percussions, Seq, Channel, Velocity, Dur, Duration %, Transpose, Speed, Play, Stop, Pen |
| **Top of the roll** | The black histogram (how many notes of each pitch), the coloured tabs and the little keyboard — they stay put while the music scrolls |
| **The roll** | Your music. Notes are black bars; selected notes are red; switched-off notes are gray |
| **Right white strip** | The time scale. Click it to put the **red marker**; numbers show bar/beat/tick |
| **Bottom line** | Small status text |

### The three note colours

- **Black** — the note is on and can be selected.
- **Red** — the note is *selected* (picked for the next operation).
- **Gray** — the note is *switched off* (visible for reference, but ignored
  by Play, Save and editing).

### Help markers (the coloured tabs)

Between the histogram and the keyboard you see little **coloured tabs**.
They show which notes the instrument actually has; a histogram bar *without*
a tab is a forbidden note — click that bar to select those notes (they go red).

To change the tabs: **Tools → Note marks (edit tabs)**. A yellow strip appears
at the top; while it is showing, **click the histogram** (or, with the second
row shown, **click the row you want at a note**) to change a tab's colour:
none → black → red → green → blue → none. While the yellow strip is showing,
it also holds a small **colour legend**: coloured squares with their names
(black, red, green, blue), so you always know what each tab colour stands for.
The tab your mouse is over gets an **orange outline**, so you can see exactly
which one a click will change, and the tab you just clicked **flashes yellow
for a moment** to confirm the change. Press **Esc** (or untick the menu item)
when you are done — RollNote then asks whether to save. Row A of the tabs is
kept in `rollnot.txt` in your home directory (the same file the original
program uses) and is loaded automatically when RollNote starts.

The release includes a demo file, **`rollnot.txt.example`**, next to the
program: copy it to `rollnot.txt` in your home directory, then adjust the
tabs. Each of its 128 lines is one note — `note  colour  line` — where colour
is 0–4 (none, black, red, green, blue) and line is 0–2 (kept from the
original, not edited yet).

### A second row of tabs (A and B)

**Tools → Second note-mark row (B)** adds an optional second row of coloured
tabs, off by default and remembered between sessions. It is useful for two
independent sets of marks, for example a melody in row A and a counter-melody
in row B.

- **A** is the top row and holds the original marks in `rollnot.txt`, the row
  the original Rollook program reads.
- **B** is the bottom row and is stored in `rollnot-b.txt` next to
  `rollnot.txt`.

While editing with two rows showing, click the row you want to change at the
note's column — an empty cell starts a new tab; the tab flashes, and the
status bar names the row. A click above the rows (in the histogram area) does
not change a tab in this mode. When you finish, the save prompt lists both
files if row B has marks. Copy both files if you move your marks to another
computer; the original program ignores row B.

---

## Choosing notes

You can pick notes in three easy ways:

1. **Click** a single note.
2. **Drag a rectangle** around a group of notes (press and hold, then move —
   wait until you see the blue box).
3. Click a **histogram bar** on top to choose one whole pitch.

While holding **Ctrl**, your click is *added* to (or removed from) what is
already picked.

To *remove* a note, click it again while holding **Ctrl**.

### Turning voices off and on (the sequence and channel squares)

Above the roll are two rows of squares:

- **Seq** (top): the **sequences** (tracks) of the file.
- **Chan** (bottom): the MIDI **channels**, 0–F.

Both rows are always visible. The **Active row** box next to them holds the
**Sequence** and **Channel** buttons: they choose which row you are working
on, and the chosen row shows a **pale green background** so you always know
which one will answer a click. You can also click a square directly in either
row — that row becomes the working row and the square is changed in one go.
Unused Seq slots (beyond the file's track count) are blank and do nothing.

- **In black squares** the voice is on.
- A **red square** means that voice is picked and will change next.
- **Gray square** means the voice is off — gray notes in the roll.

Clicking a square switches it: **on → picked → off → on**…

If you only want to work on one voice, switch the others off first so you
don't accidentally change them.

---

## Editing notes

These are the everyday jobs:

### Move a note
1. Click the note (turns red).
2. Press with the mouse on the **upper half** of it and drag.
   The note moves left/right in pitch and up/down in time.
3. Let go. (With **Shift** held, the whole group moves together.)

### Make a note longer / shorter
1. Click the note.
2. Press on the **lower half** and drag up or down. All picked notes change
   together.

### Add a new note (the Pen)
1. Click the **Pen** box (bottom-left of the left column).
2. Click on the roll where the note should start.
3. Drag downward to give it its length, or simply click.
4. Click **Pen** again to switch it off. (While the Pen is on, normal selecting
   is disabled — a click always makes a note.)

You cannot drop a new note on top of an existing one — including a gray,
switched-off note.

### Remove notes (Delete)
Pick the notes you want to remove, then press **Delete** (keyboard) or
menu **Edit → Cut**. Removed notes are set aside; **Ctrl+Z** brings them back.

### Copy and paste
1. Pick the notes.
2. **Edit → Copy**.
3. Click the **right white time strip** at the time where you want the copy —
   a red line marks the spot.
4. **Edit → Paste**.

---

## The left column buttons

Apply to all **selected** (red) notes. Set the number with the little arrows,
then press the button.

| Button | What it does |
|--------|--------------|
| **Seq** (number) | Moves selected notes to another sequence/track |
| **Channel** (number) | Moves selected notes to another voice/channel (0–15) |
| **Velocity** (number) | Sets how loud they are (0–127) |
| **Dur** (ticks) | Length of notes you insert with the Pen |
| **Duration %** + **Scale** | Makes notes longer or shorter (100 % = same) |
| **Transpose** (number) + **Apply** | Shifts them up/down in pitch (12 = one octave) |
| **P Percussions** | Shows the drum-name list (channel 9) |
| **T res** (1/1 … 1/64) | Time resolution: how fine the snapping/quantising is |
| **Speed** (1×, 1/2, 1/4) + **Play / Stop** | Listening |
| **Loop + Clear** | Repeat a dragged time range (see below) |

### Listening from a spot
1. Click the **right white time strip** to put the red marker where you want
   to start.
2. Press **Play**. Only notes that are shown black. The roll follows the
   music with a green line.
3. Press **Stop** to stop.

If you hear nothing: check your computer's volume and speakers. RollNote uses
the General MIDI sound that Windows provides.

### Looping a section

1. Tick **Loop** under the transport buttons.
2. Drag in the **white time strip** from the start to the end of the section.
   A pale teal band and two boundary lines mark the range.
3. Press **Play**. The section repeats until you press **Stop**. The speed
   buttons still apply.

**Clear** removes the range. The red marker stays independent and is still the
paste/one-shot play point.

While **Loop** is on, dragging the time strip sets the loop instead of
selecting notes by time. Turn Loop off to go back to interval selection.

The loop range is not saved in the MIDI file; opening a new file clears it.

---

## Event list (for fine-tuning)

For work the mouse cannot do: menu **Tools → Event lists…** shows every event
in two lists. Double-click (or Edit… and Delete/Replace/Insert) to change a
single event exactly. The list and the roll keep each other company: notes
you select on the roll show up selected in the list, and selecting rows in
the list selects the same notes on the roll.

---

## Saving

- Menu **File → Save** — writes back into the same file.
- Menu **File → Save As…** — choose one of four ways of writing the file
  (keep or re-arrange tracks & channels). The window tells you what each
  option does.
- Notes switched off (gray) are **not** saved. You will be warned if this
  happens.
- If you open another file while your changes are not saved, RollNote asks
  first. Selecting notes alone does not count as a change.

---

## A few tips

- The little **0**, **Zoom −**, **Zoom +** buttons (bottom of the left column)
  move to the start and make the roll bigger/smaller.
- The **keyboard and note lanes widen by themselves** when you make the window
  bigger (up to a comfortable maximum), and the keys also grow taller, so on a
  wide screen nothing is wasted.
- The note readout under the cursor speaks out loud: point at a note
  and read the little black bar — e.g. `C4  note 60 (0x3C)` — and the big blue
  text bottom-right.
- **Ctrl+Z** undoes almost anything, and **Ctrl+Y** redoes it. If you are not
  sure, press Ctrl+Z first!

---

## Credit

RollNote is an independent, modern re-creation of **ROLLOOK** (2002) by
**Johan Liljencrants**.
