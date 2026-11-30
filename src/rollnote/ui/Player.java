package rollnote.ui;

import rollnote.core.CtrlEvent;
import rollnote.core.MetaEvent;
import rollnote.core.Note;
import rollnote.core.Smf;
import rollnote.core.Song;

import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Synthesizer;
import javax.swing.Timer;
import java.io.ByteArrayInputStream;

/**
 * Playback through the Java MIDI sequencer. A temporary song is built the way
 * the original does: only enabled notes from the marker time onward; control
 * and meta events before the marker are moved to time zero (so the right
 * instruments are set up), and only events of enabled channels are included.
 */
public final class Player {
    public interface Listener {
        void playTick(long originalTick);
        void stopped();
    }

    private Sequencer seq;
    private Synthesizer synth;
    private Timer timer;
    private long baseTick;   // original song tick that maps to slice tick 0
    private final Listener listener;

    public Player(Listener listener) { this.listener = listener; }

    public boolean isPlaying() { return seq != null && seq.isRunning(); }

    /** @return null on success, error text on failure */
    public String play(Song song, long fromTick, double speedFactor) {
        return play(song, fromTick, -1, speedFactor);
    }

    /**
     * Play from {@code fromTick}; when {@code loopEndTick > fromTick}, play the
     * sliced range [fromTick, loopEndTick) and repeat it until stopped.
     */
    public String play(Song song, long fromTick, long loopEndTick, double speedFactor) {
        stop();
        boolean looping = loopEndTick > fromTick;
        try {
            byte[] bytes = Smf.write(slice(song, fromTick, looping ? loopEndTick : -1),
                    1, false, false);
            Sequence sequence = MidiSystem.getSequence(new ByteArrayInputStream(bytes));

            // open a synthesizer (Gervill GM soft synth on this system)
            Synthesizer sy = MidiSystem.getSynthesizer();
            sy.open();
            synth = sy;      // assigned immediately so a later failure still closes it
            // raise each channel's volume controller 7 so the notes are audible
            try {
                for (int ch = 0; ch < 16; ch++)
                    sy.getReceiver().send(new ShortMessage(ShortMessage.CONTROL_CHANGE, ch, 7, 127), -1);
            } catch (Exception ignored) {}

            Sequencer s = MidiSystem.getSequencer(false);
            s.open();
            s.getTransmitter().setReceiver(sy.getReceiver());
            s.setSequence(sequence);
            s.setTempoFactor((float) speedFactor);
            if (looping) {
                s.setLoopStartPoint(0);
                s.setLoopEndPoint(sequence.getTickLength());
                s.setLoopCount(Sequencer.LOOP_CONTINUOUSLY);
            }
            baseTick = fromTick;
            seq = s;
            s.start();
            timer = new Timer(80, e -> {
                if (seq == null || !seq.isRunning()) {
                    stop();
                    return;
                }
                listener.playTick(baseTick + seq.getTickPosition());
            });
            timer.start();
            return null;
        } catch (Exception ex) {
            stop();
            return "Playback failed: " + ex.getMessage();
        }
    }

    public void stop() {
        if (timer != null) { timer.stop(); timer = null; }
        if (seq != null) {
            try { seq.stop(); seq.close(); } catch (Exception ignored) {}
            seq = null;
        }
        if (synth != null) {
            try { synth.close(); } catch (Exception ignored) {}
            synth = null;
        }
        listener.stopped();
    }

    /** public for the headless loop-slicing test; callers use play() */
    public static Song slice(Song song, long from, long to) {
        boolean loop = to > from;
        Song s = new Song();
        s.division = song.division;
        s.formatIn = 1;
        s.tempoMicros = song.tempoMicros;
        boolean[] chanHasNotes = new boolean[16];
        boolean[] chanEnabled = new boolean[16];
        for (Note n : song.notes) {
            chanHasNotes[n.channel] = true;
            if (n.enabled) chanEnabled[n.channel] = true;
        }

        for (Note n : song.notes) {
            if (!n.enabled) continue;
            if (n.end() <= from) continue;
            if (loop && n.start >= to) continue;
            long start = Math.max(n.start, from);
            // keep one tick of silence before the loop seam for the note-offs
            long end = loop ? Math.min(n.end(), to - 1) : n.end();
            if (end <= start) continue;
            s.notes.add(new Note(n.note, n.velocity, start - from, end - start,
                    n.channel, n.track));
        }
        for (CtrlEvent c : song.ctrls) {
            // skip only fully disabled channels; keep controller-only passages
            if (chanHasNotes[c.channel] && !chanEnabled[c.channel]) continue;
            if (loop && c.time >= to) continue;
            long t = c.time >= from ? c.time - from : 0;
            s.ctrls.add(new CtrlEvent(c.track, c.channel, t, c.status, c.d1, c.d2));
        }
        boolean hasTempo = false;
        for (MetaEvent m : song.metas) {
            if (loop && m.time >= to) continue;
            if (m.type == 0x51) hasTempo = true;
            long t = m.time >= from ? m.time - from : 0;
            s.metas.add(new MetaEvent(m.track, t, m.type, m.data.clone()));
        }
        if (!hasTempo) {
            byte[] d = new byte[]{(byte) (song.tempoMicros >> 16), (byte) (song.tempoMicros >> 8), (byte) song.tempoMicros};
            s.metas.add(new MetaEvent(0, 0, 0x51, d));
        }
        if (loop) {
            long len = to - from;
            // release everything just before the seam; the sequence itself ends
            // at len, so the sequencer can loop cleanly
            if (len > 1) {
                for (int ch = 0; ch < 16; ch++) {
                    s.ctrls.add(new CtrlEvent(0, ch, len - 1, 0xB0, 64, 0));  // sustain off
                    s.ctrls.add(new CtrlEvent(0, ch, len - 1, 0xB0, 123, 0)); // all notes off
                }
            }
            // a harmless length marker, so the sequence reaches the loop end
            s.metas.add(new MetaEvent(0, len, 0x01, new byte[0]));
        }
        return s;
    }

    /** slice from a point to the end of the song (used by ordinary playback) */
    public static Song slice(Song song, long from) {
        return slice(song, from, -1);
    }
}
