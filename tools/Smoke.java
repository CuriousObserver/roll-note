import rollnote.core.*;;
import java.nio.file.*;

public class Smoke {
    public static void main(String[] a) throws Exception {
        byte[] in = Files.readAllBytes(Path.of(a[0]));
        Song s = Smf.read(in);
        System.out.println("fmt=" + s.formatIn + " ppq=" + s.division + " tempo=" + s.tempoMicros);
        System.out.println("notes=" + s.notes.size() + " ctrl=" + s.ctrls.size()
                + " metas=" + s.metas.size() + " end=" + s.endTime()
                + " tracks=" + s.trackCount() + " name=" + s.sourceName);
        int min = 999, max = -1;
        long minT = Long.MAX_VALUE, maxT = 0;
        for (Note n : s.notes) {
            min = Math.min(min, n.note); max = Math.max(max, n.note);
            minT = Math.min(minT, n.start); maxT = Math.max(maxT, n.end());
        }
        System.out.println("pitch " + min + ".." + max + "  time " + minT + ".." + maxT);
        for (MetaEvent m : s.metas) {
            if (m.type == 0x51) System.out.println("tempo meta at " + m.time + " -> " + m.text());
            if (m.type == 0x58) System.out.println("timesig meta at " + m.time + " -> " + m.text());
        }
        byte[] out = Smf.write(s, 1, false, false);
        Files.write(Path.of(a[1]), out);
        Song s2 = Smf.read(out);
        System.out.println("roundtrip: notes=" + s2.notes.size() + " ctrl=" + s2.ctrls.size()
                + " metas=" + s2.metas.size() + " end=" + s2.endTime());
        boolean ok = s.notes.size() == s2.notes.size() && s.endTime() == s2.endTime();
        long t0 = 0, d0 = 0;
        int i = 0;
        for (Note n : s.notes) for (Note n2 : s2.notes) if (n2.start == n.start && n2.note == n.note) { t0 += n2.start; d0 += n2.dur; i++; break; }
        System.out.println("matched=" + i + "/" + s.notes.size() + " all=" + ok);

        // running status is preserved across a meta event (common in SMF files)
        byte[] running = new byte[] {
            0x4D, 0x54, 0x68, 0x64, 0, 0, 0, 6, 0, 0, 0, 1, 0x01, (byte) 0xE0,
            0x4D, 0x54, 0x72, 0x6B, 0, 0, 0, 15,
            0x00, (byte) 0x90, 60, 100,
            0x00, (byte) 0xFF, 0x01, 0x00,       // meta text: running status must survive
            0x10, 60, 0,                          // running-status note-off
            0x00, (byte) 0xFF, 0x2F, 0x00
        };
        try {
            Song rs = Smf.read(running);
            boolean okRunning = rs.notes.size() == 1
                    && rs.notes.get(0).note == 60 && rs.notes.get(0).dur == 16;
            for (MetaEvent m : rs.metas) if (m.type == 0x40) okRunning = false;
            System.out.println("running status across meta: "
                    + (okRunning ? "PASS" : "FAIL"));
        } catch (Smf.FormatException e) {
            System.out.println("running status across meta: FAIL (" + e.getMessage() + ")");
        }

        // malformed input must be reported as FormatException, not a crash
        try {
            Smf.read(java.util.Arrays.copyOf(in, in.length - 3));
            System.out.println("truncated file: FAIL (no exception)");
        } catch (Smf.FormatException e) {
            System.out.println("truncated file: PASS (" + e.getMessage() + ")");
        }

        // an event whose payload crosses its own track boundary must be rejected
        byte[] evil = new byte[] {
            0x4D, 0x54, 0x68, 0x64, 0, 0, 0, 6, 0, 1, 0, 2, 0x01, (byte) 0xE0,
            0x4D, 0x54, 0x72, 0x6B, 0, 0, 0, 4,          // track 0: 4 bytes
            0x00, (byte) 0xFF, 0x01, 0x05,               // meta text claiming 5 bytes
            0x4D, 0x54, 0x72, 0x6B, 0, 0, 0, 3,          // track 1: 3 bytes
            0x00, (byte) 0xFF, 0x2F, 0x00
        };
        try {
            Smf.read(evil);
            System.out.println("track-overrun file: FAIL (no exception)");
        } catch (Smf.FormatException e) {
            System.out.println("track-overrun file: PASS (" + e.getMessage() + ")");
        }
    }
}
