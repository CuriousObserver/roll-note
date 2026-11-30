import rollnote.core.Note;
import rollnote.core.NoteMarks;
import rollnote.core.Song;
import rollnote.ui.HeaderView;
import rollnote.ui.RollView;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.concurrent.atomic.AtomicInteger;

/** EDT-level logic test for the mouse gestures (no Robot needed). */
public class ViewLogicTest {
    static int fails = 0;
    static final double PPT = 34.0 / 240.0;

    public static void main(String[] a) throws Exception {
        SwingUtilities.invokeAndWait(ViewLogicTest::run);
        System.out.println(fails == 0 ? "ALL CHECKS PASSED" : fails + " CHECKS FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static void run() {
        Song s = new Song();
        s.division = 240;
        AtomicInteger changes = new AtomicInteger();
        AtomicInteger sels = new AtomicInteger();
        AtomicInteger marked = new AtomicInteger(-1);
        AtomicInteger markedRow = new AtomicInteger(-1);
        AtomicInteger sizeAtUndo = new AtomicInteger(-1);
        java.util.concurrent.atomic.AtomicLong loopS =
                new java.util.concurrent.atomic.AtomicLong(-1);
        java.util.concurrent.atomic.AtomicLong loopE =
                new java.util.concurrent.atomic.AtomicLong(-1);
        RollView.Listener listener = new RollView.Listener() {
            @Override public void pushUndo() { sizeAtUndo.set(s.notes.size()); }
            @Override public void changed() { changes.incrementAndGet(); }
            @Override public void selectionChanged() { sels.incrementAndGet(); }
            @Override public void hover(String st) {}
            @Override public void pointerHover(int note, long tick) {}
            @Override public void markerChanged(long tick) {}
            @Override public void noteMarkClicked(int note, int row) { marked.set(note); markedRow.set(row); }
            @Override public void loopChanged(long start, long end) { loopS.set(start); loopE.set(end); }
        };
        RollView v = new RollView(s, listener);
        v.setInsertDefaults(0, 0, 100, 120);
        v.setQuantRes(30);
        JFrame f = new JFrame();
        f.add(v);
        f.setSize(900, 820);
        f.setVisible(true);
        v.setSize(885, 800);   // mimic the viewport width; refit the lane width
        v.refit();

        // 1) pen insert
        v.setPenMode(true);
        press(v, px(v, 60), py(v, 2400));
        drag(v, px(v, 60), py(v, 2520));
        release(v, px(v, 60), py(v, 2520));
        v.setPenMode(false);
        check("pen inserted one note", s.notes.size() == 1);
        Note n = s.notes.get(0);
        check("pen note pitch", n.note == 60);
        check("pen note start on grid", n.start == 2400);
        check("pen note duration dragged", n.dur == 120);
        check("pen note selected", n.selected);
        check("pen insert snapshot is pre-insert", sizeAtUndo.get() == 0);

        // 2) move drag: upper half, +7 semitones, +120 ticks
        press(v, px(v, 60), py(v, 2400) + 1);
        drag(v, px(v, 67), py(v, 2520));
        release(v, px(v, 67), py(v, 2520));
        check("moved pitch +7", n.note == 67);
        check("moved start +120 on grid", n.start == 2520);
        check("moved dur unchanged", n.dur == 120);

        // 3) DUR drag (lower half). Down, part-way back, fully back:
        //    every step must derive from the SNAPSHOT (base dur), never compound.
        int durPressY = py(v, 2600);
        long baseDur = 120;
        press(v, px(v, 67), durPressY);
        long pressQ = q(ty(v, durPressY));
        drag(v, px(v, 67), py(v, 2720));
        long dt1 = q(ty(v, py(v, 2720))) - pressQ;
        check("dur down applied", n.dur == baseDur + dt1 && n.dur > baseDur);
        long afterFirst = n.dur;
        drag(v, px(v, 67), py(v, 2660));
        long dt2 = q(ty(v, py(v, 2660))) - pressQ;
        check("dur snapshot (no compounding)", n.dur == baseDur + dt2 && n.dur < afterFirst);
        drag(v, px(v, 67), durPressY);
        release(v, px(v, 67), durPressY);
        check("dur back to base", n.dur == baseDur);

        // 4) rectangle select (note now spans ticks 2520..2640)
        press(v, px(v, 55), py(v, 2500));
        drag(v, px(v, 75), py(v, 2700));
        release(v, px(v, 75), py(v, 2700));
        check("rect selects note", n.selected);

        // 5) time-bar interval selection (the white ruler on the right)
        Note n2 = new Note(62, 100, 3000, 120, 0, 0);
        s.notes.add(n2);
        int rulerX = RollView.MARGIN + 128 * v.cell + 10;
        press(v, rulerX, py(v, 2350));
        drag(v, rulerX, py(v, 2650));
        release(v, rulerX, py(v, 2650));
        check("ruler drag selects notes in the interval", n.selected && !n2.selected);
        check("ruler drag sets the marker", v.getMarker() == q(ty(v, py(v, 2650))));

        // ctrl-drag accumulates by XOR
        press(v, rulerX, py(v, 2950), InputEvent.CTRL_DOWN_MASK);
        drag(v, rulerX, py(v, 3150));
        release(v, rulerX, py(v, 3150), InputEvent.CTRL_DOWN_MASK);
        check("ctrl ruler drag adds notes", n.selected && n2.selected);

        press(v, rulerX, py(v, 2500), InputEvent.CTRL_DOWN_MASK);
        drag(v, rulerX, py(v, 2700));
        release(v, rulerX, py(v, 2700), InputEvent.CTRL_DOWN_MASK);
        check("ctrl ruler drag un-selects overlapped notes", !n.selected && n2.selected);

        // a plain click only sets the marker; the selection stays untouched
        boolean n2selBefore = n2.selected;
        press(v, rulerX, py(v, 4000));
        release(v, rulerX, py(v, 4000));
        check("ruler click keeps the selection", n2.selected == n2selBefore);
        check("ruler click sets the marker", v.getMarker() == q(ty(v, py(v, 4000))));

        // shift-drag inside the ruler moves the selection
        press(v, rulerX, py(v, 3420), InputEvent.SHIFT_DOWN_MASK);
        drag(v, rulerX, py(v, 3120));
        release(v, rulerX, py(v, 3120), InputEvent.SHIFT_DOWN_MASK);
        check("shift-drag in the ruler moves the selection", n2.start == 2700);

        // 6) loop mode: drag in the ruler sets the range; clicks keep it
        v.setLoopMode(true);
        long m0 = v.getMarker();
        long l0 = q(ty(v, py(v, 4800))), l1 = q(ty(v, py(v, 5100)));
        press(v, rulerX, py(v, 4800));
        drag(v, rulerX, py(v, 5100));
        release(v, rulerX, py(v, 5100));
        check("loop drag sets the range", v.hasLoop()
                && v.getLoopStart() == l0 && v.getLoopEnd() == l1);
        check("loop drag reports the range", loopS.get() == l0 && loopE.get() == l1);
        check("loop drag leaves the marker alone", v.getMarker() == m0);
        press(v, rulerX, py(v, 5400));
        drag(v, rulerX, py(v, 5100));
        release(v, rulerX, py(v, 5100));
        check("upward loop drag is normalized",
                v.getLoopStart() == l1 && v.getLoopEnd() == q(ty(v, py(v, 5400))));
        long keepS = v.getLoopStart(), keepE = v.getLoopEnd();
        press(v, rulerX, py(v, 5400));
        release(v, rulerX, py(v, 5400));
        check("loop click keeps the old range",
                v.getLoopStart() == keepS && v.getLoopEnd() == keepE);
        v.clearLoop();
        check("loop clear", !v.hasLoop() && loopS.get() == -1 && loopE.get() == -1);
        v.setLoopMode(false);

        // 7) pinned header: a histogram click reports the note in marks mode
        HeaderView h = new HeaderView(v, s, new NoteMarks(), listener);
        h.setSize(885, RollView.HIST_H + v.keyH);
        h.setMarksMode(true);
        press(h, px(v, 60), 30);
        release(h, px(v, 60), 30);
        check("marks mode histogram click reports note", marked.get() == 60);
        check("marks click defaults to row A", markedRow.get() == 0);
        h.setMarksMode(false);

        // 8) pen insertion must also refuse a disabled note underneath
        Note disabled = new Note(72, 100, 3000, 120, 0, 0);
        disabled.enabled = false;
        s.notes.add(disabled);
        int beforePen = s.notes.size();
        v.setPenMode(true);
        press(v, px(v, 72), py(v, 3000));
        drag(v, px(v, 72), py(v, 3120));
        release(v, px(v, 72), py(v, 3120));
        v.setPenMode(false);
        check("pen refuses disabled overlap", s.notes.size() == beforePen);

        // 9) selection-only actions refresh but never mark the model changed
        changes.set(0);
        sels.set(0);
        press(v, px(v, 67), py(v, 2520) + 2);
        release(v, px(v, 67), py(v, 2520) + 2);
        check("note click is selection-only", changes.get() == 0 && sels.get() > 0);
        press(v, px(v, 67), py(v, 2520) + 2);
        drag(v, px(v, 68), py(v, 2640));
        release(v, px(v, 68), py(v, 2640));
        check("note drag is a model change", changes.get() > 0);

        f.dispose();
    }

    static int px(RollView v, int note) { return RollView.MARGIN + note * v.cell + 2; }
    static int py(RollView v, long tick) { return (int) (tick * PPT); }

    static long q(long t) { return Math.max(0, ((t + 15) / 30) * 30); }
    static long ty(RollView v, int y) { return (long) Math.floor(Math.max(0, y) / PPT); }

    static void press(Component c, int x, int y) { press(c, x, y, 0); }
    static void drag(Component c, int x, int y) { drag(c, x, y, 0); }
    static void release(Component c, int x, int y) { release(c, x, y, 0); }

    static void press(Component c, int x, int y, int mods) {
        c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), mods, x, y, 1, false));
    }
    static void drag(Component c, int x, int y, int mods) {
        c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_DRAGGED, System.currentTimeMillis(), mods, x, y, 1, false));
    }
    static void release(Component c, int x, int y, int mods) {
        c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), mods, x, y, 1, false));
    }

    static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + name);
        if (!ok) fails++;
    }
}
