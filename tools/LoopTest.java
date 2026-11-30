import rollnote.core.CtrlEvent;
import rollnote.core.MetaEvent;
import rollnote.core.Note;
import rollnote.core.Song;
import rollnote.ui.Player;

/** Boundary checks for the loop slice handed to the MIDI sequencer. */
public class LoopTest {
    static int fails = 0;

    public static void main(String[] a) {
        Song s = new Song();
        s.division = 480;
        s.tempoMicros = 500000;
        s.notes.add(new Note(60, 100, 0, 1000, 0, 0));      // crosses loop start
        s.notes.add(new Note(62, 100, 500, 100, 1, 0));     // wholly inside
        s.notes.add(new Note(64, 100, 1500, 100, 2, 0));    // after the loop
        s.notes.add(new Note(65, 100, 950, 200, 3, 0));     // crosses loop end
        Note off = new Note(67, 100, 200, 100, 4, 0);
        off.enabled = false;
        s.notes.add(off);                                    // disabled: excluded
        s.ctrls.add(new CtrlEvent(0, 0, 100, 0xC0, 5, 0));   // before start -> 0
        s.ctrls.add(new CtrlEvent(0, 1, 450, 0xB0, 7, 100)); // inside -> 50
        s.ctrls.add(new CtrlEvent(0, 2, 1200, 0xB0, 7, 100));// after end: excluded
        byte[] t0 = {0x07, (byte) 0xA1, 0x20};               // 500000 us
        byte[] t1 = {0x09, 0x27, (byte) 0xC0};               // 600000 us
        s.metas.add(new MetaEvent(0, 0, 0x51, t0));          // before start -> 0
        s.metas.add(new MetaEvent(0, 1200, 0x51, t1));       // after end: excluded

        long from = 400, to = 1100;
        Song l = Player.slice(s, from, to);
        long len = to - from;

        check("inside note shifted", note(l, 62).start == 100
                && note(l, 62).dur == 100);
        check("note crossing start clipped", note(l, 60).start == 0
                && note(l, 60).dur == 600);
        check("note crossing end clipped", note(l, 65).start == 550
                && note(l, 65).dur == len - 1 - 550);
        check("note after loop excluded", note(l, 64) == null);
        check("disabled note excluded", note(l, 67) == null);
        check("only three notes", l.notes.size() == 3);

        check("program before start moved to 0", hasCtrl(l, 0, 0, 0xC0, 5));
        check("controller inside shifted", hasCtrl(l, 1, 50, 0xB0, 7));
        check("controller after loop excluded", !hasCtrl(l, 2, 800, 0xB0, 7));
        int offCount = 0, sustainOff = 0;
        for (CtrlEvent c : l.ctrls) {
            if (c.status == 0xB0 && c.d1 == 123 && c.time == len - 1) offCount++;
            if (c.status == 0xB0 && c.d1 == 64 && c.d2 == 0 && c.time == len - 1) sustainOff++;
        }
        check("all-notes-off at the seam", offCount == 16);
        check("sustain-off at the seam", sustainOff == 16);
        check("loop length marker", hasMeta(l, len, 0x01));
        check("tempo after loop excluded", !hasMeta(l, 800, 0x51));
        check("loop end time", l.endTime() == len);

        // ordinary playback (no loop) still keeps later events
        Song tail = Player.slice(s, 400);
        check("plain slice keeps later notes", tail.notes.size() == 4);
        check("plain slice is not clipped", note(tail, 64) != null);
        check("plain slice keeps tempo after from", hasMeta(tail, 800, 0x51));

        System.out.println(fails == 0 ? "LOOP CHECKS PASSED" : fails + " LOOP CHECKS FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static Note note(Song s, int pitch) {
        for (Note n : s.notes) if (n.note == pitch) return n;
        return null;
    }

    static boolean hasCtrl(Song s, int ch, long t, int status, int d1) {
        for (CtrlEvent c : s.ctrls)
            if (c.channel == ch && c.time == t && c.status == status && c.d1 == d1) return true;
        return false;
    }

    static boolean hasMeta(Song s, long t, int type) {
        for (MetaEvent m : s.metas) if (m.time == t && m.type == type) return true;
        return false;
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + what);
        if (!ok) fails++;
    }
}
