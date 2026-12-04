# RollNote — Development

Architecture, build, packaging and release notes for maintainers.
For end users see [USER_GUIDE.md](USER_GUIDE.md).

## What this is

RollNote is a clean-room **Java 11+ / Swing** re-implementation of the design of
**ROLLOOK**, the paper-roll MIDI editor by Johan Liljencrants (2002). The
original's `rollook.doc` manual and its embedded screenshots plus behavioral
probing of the original (it runs under Wine) served as the specification. No
original Pascal source or binary is used; see [LICENSE](../LICENSE).

The app intentionally ships a **single main window** while keeping the
original's layout (sequence/channel matrix on top, controls in the left column,
roll + histogram + keyboard on the right) — the original's multiple windows
(event lists, chord analysis, note clipboard, meta dialogs) are folded into
dialogs.

## Design

```
src/rollnote/
├── Main.java            entry point; optional file arg, rollnote.test/rollnote.debug flags
├── core/                no Swing. Pure model + SMF codec.
│   ├── Song.java        model: division, tempo, notes, ctrl/meta events
│   ├── Note.java        note record (pitch, vel, start, dur, channel, track, selected, enabled)
│   ├── CtrlEvent.java   non-note channel event (program, controller, aftertouch, bend)
│   ├── MetaEvent.java   meta/sysex event with display helpers
│   ├── NoteMarks.java   help-marker tabs: per-note colours in the original
│   │                    rollnot.txt format ("note colour line"); the line
│   │                    states are preserved verbatim (not edited yet)
│   ├── Smf.java         own SMF format 0/1 read+write; note on/off pairing; format
│   │                    conversions (0/1 x keep/zero channel, track=channel)
│   └── NoteName.java    pitch numbering helpers (C0=12)
└── ui/                  Swing
    ├── MainWindow.java  frame, menus, left rail, channel matrix, storage ops,
    │                    clipboard (cut/copy/paste), undo stack, save-as dialog
    ├── RollView.java    the scrolling note field: all mouse gestures (select,
    │                    rect, Ctrl-XOR, Shift-drag, move/duration, pen insert,
    │                    marker, play line, hover chip/lane highlight) plus the
    │                    time ruler. Lane width re-fits to the view width on
    │                    resize (MIN_CELL..MAX_CELL px/semitone); the keyboard
    │                    height grows with it (KEY_H_MIN..KEY_H_MAX). Implements
    │                    Scrollable: tracks the viewport width, and tracks the
    │                    viewport *height* only while the song is shorter than
    │                    the window (paper always fills the screen).
    ├── HeaderView.java  the pinned top band (octave labels, histogram, note-mark
    │                    tabs, keyboard), set as the scroll pane's column header
    │                    so it never scrolls; shares lane metrics with RollView
    │                    (cell/keyH) and owns the marks-mode and histogram clicks
    ├── Player.java      javax.sound.midi playback: slice from marker, enabled
    │                    channels only, earlier events forced to time 0; Gervill
    │                    synth is connected explicitly (no receiver bug!)
    ├── Dialogs.java     event lists + editors, save-as options, percussion/GM
    │                    pickers. The event-list window reads the song through a
    │                    supplier and mirrors the roll selection in both
    │                    directions (MainWindow refreshes open dialogs on every
    │                    change)
    ├── Gm.java          General MIDI program + percussion tables
    └── NoteName2.java   pitch numbering helpers (C-1=0) — dup of core for UI use
```

Key behaviors worth keeping an eye on when extending:

- **States**: enabled (black) / selected (red) / disabled (gray) per note.
  The top channel matrix cycles on→selected→off. Pen insertion checks every
  note in the model, including disabled ones, so re-enabling cannot reveal an
  overlap.
- **SMF running status** survives meta events (sysex clears it); other system
  status bytes are rejected. The parser regression in `Smoke` covers this.
- **Event lists** rebuild on a content hash rather than just event counts, and
  undo/reload forces a rebuild because each row holds a concrete object
  reference from the current Song.
- **Sequence/channel matrix**: both rows are always visible (Seq above, Chan
  below, 16 slots each; unused sequence slots are blank). The "Active row"
  box (the original's Sel.) holds the Sequence/Channel radios, which choose
  the active row, highlighted pale green; clicking any square edits that row
  and moves the selector. Cells show enabled/selected/disabled aggregates for
  that track or channel; the three-state cycle and undo rules match the
  original.
- **Note marks**: coloured tabs above the keyboard, edited in a mode toggled
  by Tools → Note marks (histogram clicks cycle none/black/red/green/blue
  while the yellow banner is up). Tabs render in a pale tray, one pixel apart,
  with a short yellow halo around the tab just changed. Loaded at startup from
  `rollnot.txt` in the working or home directory and written back in the
  original CRLF format; the user is prompted before saving when leaving the
  mode.
- **Second mark row B**: optional, off by default, toggled by Tools → Second
  note-mark row (B) and remembered in the `secondMarkRow` preferences key.
  Row A is the original row in `rollnot.txt`; row B is stored separately as
  128 lines of `note colour` in `rollnot-b.txt` so the original program still
  reads row A. With two rows shown, a marks click must land on a tab row and
  selects A/B by its y position; with one row the old click-anywhere behaviour
  is kept. The header draws one or two rows in the same tray and shrinks the
  histogram bars accordingly.
- **Loop playback**: a session-only loop range is dragged in the white time
  bar when Loop is on. `RollView` draws the teal band and converts the drag to
  start/end ticks; `Player.play(song, from, loopEnd, speed)` slices the range,
  clips notes, moves setup events to 0, adds sustain-off + all-notes-off at
  the seam and a length marker, then runs the sequencer with
  `LOOP_CONTINUOUSLY`. The range is
  independent of the red marker, is not saved in the MIDI file, and clears on
  file load. Clear stops playback and removes the range.
- **Disabled notes are filtered out of Save + Play** (documented behavior).
- **Undo/Redo** is a snapshot stack (80 entries); selections are not undoable
  and selection-only changes do not mark the file dirty (`selectionChanged()`
  vs `changed()`). Undo/redo keep the marker, zoom and pen state. Event-dialog
  edits snapshot only once the user confirms, not when Cancel is pressed.
- Save remembers the format/options last chosen in Save As, so Ctrl+S keeps
  writing the same arrangement; opening another file warns about unsaved
  edits.
- Clipboard keeps the original ±2900-note warning semantics.
- The 16-bit original's quirks: resolution quantization, min duration = T res,
  pen cannot stack on existing notes, drag duration is absolute.

## Build

Plain `javac`; no build system needed.

```
./build.sh                               # compile -> out/ (also copies help.txt)
./run.sh your-file.mid                   # run (or: java -cp out rollnote.Main file.mid)
```

Requires JDK 11+ to run. Set `-Drollnote.debug=true` to see operation logging.

## Packaging (no-install app images)

`jpackage` + `jlink` (JDK 17+):

```
# Linux:  needs JAVA_HOME (e.g. JDK 17 at ~/.local/opt/temurin17)
JAVA_HOME=~/.local/opt/temurin17 ./build_dist.sh     # -> dist/RollNote-linux.zip

# Windows:
powershell -ExecutionPolicy Bypass -File build_dist.ps1  # -> dist/RollNote-windows.zip
```

Each zip contains a trimmed Java runtime (`java.base,java.desktop`) + the app:
unzip anywhere, double-click `RollNote.exe` — no install, no JRE needed.

## Releases (GitHub Actions)

`.github/workflows/release.yml` runs on every `v*` tag (and manually via
"workflow_dispatch"). It builds on `windows-latest` and `ubuntu-latest`:
checkout → setup-java (Temurin 17) → compile → jar → jpackage app-image → zip →
upload artifact → attach to GitHub Release (`softprops/action-gh-release`).

To publish: `git tag v1.0.1 && git push origin main --tags`.

Troubleshooting notes from history:
- `setup-java@v4` deprecated → use `v5`; `cache: none` is rejected by new
  runners → drop the key.
- Always create `dist/` before `Compress-Archive`.
- Tests (Robot driver tools in `tools/`) require a real X display `:1`.

## Testing

`tools/` contains CLI tests (`Smoke`, `Conv` — codec round-trip and the four
save-format options) and X11 Robot drivers for UI smoke tests
(`Drive`, `Sweep`, `LayoutDrive`, `Snap`). They are kept as references; the CI
only does a compile + packaging build, not UI tests.

## Sample data

`samples/` and non-source assets are intentionally **not** in the repo:
copyrighted recordings and any screenshots/videos are excluded via
`.gitignore`.

## Inspirations & credits

- Johan Liljencrants — ROLLOOK (2002), design reference
