package rollnote.ui;

import rollnote.core.Note;
import rollnote.core.NoteMarks;
import rollnote.core.Song;

import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * The fixed top band of the display: octave labels, note histogram,
 * note-mark tabs and the keyboard. Pinned above the scrolling roll as the
 * scroll pane's column header, sharing the lane metrics with {@link RollView}
 * so the columns stay aligned.
 */
public class HeaderView extends JPanel {
    private static final long serialVersionUID = 1L;

    private final RollView view;            // shared lane metrics (cell, keyH)
    private final RollView.Listener listener;
    private Song song;
    private NoteMarks marks = new NoteMarks();
    private boolean marksMode;

    private int highlighted = -1;           // percussion picker column
    private int[] statSel = new int[128], statEn = new int[128], statDis = new int[128];
    private boolean statsDirty = true;

    private int mx = -1, my = -1;           // hover chip (note-marks editing)
    private String hoverText = "";
    private int lastHoverNote = -2;
    private int hoverCol = -1;              // hovered tab column (marks mode)
    private int hoverRow = -1;              // 0 = row A, 1 = row B
    private int flashCol = -1;              // tab just changed (brief halo)
    private int flashRow = -1;
    private Timer flashTimer;
    private boolean secondRow;              // show optional row B

    public HeaderView(RollView view, Song song, NoteMarks marks, RollView.Listener listener) {
        this.view = view;
        this.song = song;
        this.marks = marks;
        this.listener = listener;
        setBackground(RollView.BG);
        MouseAdapter m = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { doPress(e); }
            @Override public void mouseMoved(MouseEvent e) { doMove(e); }
            @Override public void mouseExited(MouseEvent e) { clearHover(); }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    public void setSong(Song s) { song = s; statsDirty = true; repaint(); }
    public void setMarks(NoteMarks m) { marks = m; repaint(); }
    public void setSecondRow(boolean b) {
        secondRow = b;
        flashCol = flashRow = -1;
        hoverCol = hoverRow = -1;
        if (flashTimer != null) flashTimer.stop();
        repaint();
    }
    public void setMarksMode(boolean b) {
        marksMode = b;
        flashCol = flashRow = -1;
        if (flashTimer != null) flashTimer.stop();
        clearHover();
        repaint();
    }
    public void highlightNote(int note) { highlighted = note; repaint(); }
    public void clearHighlightNote() { highlighted = -1; repaint(); }
    public void refreshStats() { statsDirty = true; repaint(); }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(view.getPreferredSize().width, RollView.HIST_H + view.keyH);
    }

    private int xFor(int n) { return RollView.MARGIN + n * view.cell; }
    private int noteAtX(int x) { return Math.max(0, Math.min(127, (x - RollView.MARGIN) / view.cell)); }
    private int rollW() { return RollView.MARGIN + 128 * view.cell; }
    private int topH() { return RollView.HIST_H + view.keyH; }
    private int tabH() { return Math.max(10, Math.min(16, view.cell * 3 / 2)); }
    private int rowGap() { return 2; }
    private int rowTop(int row) {
        int tabH = tabH();
        int bottomTop = RollView.HIST_H - tabH - 2;
        int topTop = bottomTop - (secondRow ? tabH + rowGap() : 0);
        return topTop + row * (tabH + rowGap());
    }
    private int rowAtY(int y) {
        for (int r = 0; r < (secondRow ? 2 : 1); r++) {
            int top = rowTop(r);
            if (y >= top && y < top + tabH()) return r;
        }
        return -1;
    }
    private byte[] colorsFor(int row) { return row == 0 ? marks.color : marks.colorB; }

    private void ensureStats() {
        if (!statsDirty) return;
        statSel = new int[128];
        statEn = new int[128];
        statDis = new int[128];
        for (Note n : song.notes) {
            if (n.selected) statSel[n.note]++;
            else if (n.enabled) statEn[n.note]++;
            else statDis[n.note]++;
        }
        statsDirty = false;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        ensureStats();
        Graphics2D gr = (Graphics2D) g;
        Rectangle clip = gr.getClipBounds();
        gr.setColor(RollView.BG);
        gr.fillRect(clip.x, clip.y, clip.width, clip.height);

        int max = 1;
        for (int n = 0; n < 128; n++) {
            int c = statSel[n] + statEn[n] + statDis[n];
            if (c > max) max = c;
        }
        int baseline = RollView.HIST_H;

        // octave labels in their own clear band, scaled with the lane width
        int labelSize = Math.max(11, Math.min(18, 11 + (view.cell - 6)));
        Font labelFont = new Font("SansSerif", Font.BOLD, labelSize);
        FontMetrics labelFm = gr.getFontMetrics(labelFont);
        int bandH = labelFm.getHeight() + 2;

        gr.setColor(new Color(0xD0D0D0));
        for (int n = 0; n < 128; n++) {          // lane lines start below the band
            gr.drawLine(xFor(n), bandH, xFor(n), baseline);
        }
        // bars end above the note-mark rows, with a small gap.
        // each row is taller than a lane so marks read at a glance
        int tabH = tabH();
        int rowGap = rowGap();
        int gap = 2;
        int bottomTop = baseline - tabH - gap;       // row B when shown
        int rows = secondRow ? 2 : 1;
        int topTop = bottomTop - (rows - 1) * (tabH + rowGap);
        int trayTop = topTop - 1;
        int trayH = rows * tabH + (rows - 1) * rowGap + 2;
        int barBase = trayTop - 1;                   // gap between bars and rows
        int barH = barBase - bandH - 2;
        for (int n = 0; n < 128; n++) {
            int x = xFor(n) + 1;
            if (statDis[n] > 0) {
                int h = Math.max(1, (int) ((long) statDis[n] * barH / max));
                gr.setColor(new Color(0xC8C8C8));
                gr.fillRect(x, barBase - h, view.cell - 1, h);
            }
            if (statEn[n] > 0) {
                int h = Math.max(1, (int) ((long) statEn[n] * barH / max));
                gr.setColor(Color.BLACK);
                gr.fillRect(x, barBase - h, view.cell - 1, h);
            }
            if (statSel[n] > 0) {
                int h = Math.max(1, (int) ((long) statSel[n] * barH / max));
                gr.setColor(RollView.COL_SELECTED);
                gr.fillRect(x, barBase - h, view.cell - 1, h);
            }
        }
        // pale tray behind the rows: the band reads as its own control row
        int laneW = 128 * view.cell;
        // rightmost lane line above the band only (no border beside the tray)
        gr.setColor(new Color(0xD0D0D0));
        gr.drawLine(rollW(), bandH, rollW(), trayTop);
        gr.setColor(new Color(0xE7E7DD));
        gr.fillRect(RollView.MARGIN, trayTop, laneW + 1, trayH);  // even with keyboard
        gr.setColor(new Color(0xB8B8AC));
        gr.drawLine(RollView.MARGIN, trayTop, rollW(), trayTop);
        gr.drawLine(RollView.MARGIN, trayTop + trayH - 1, rollW(), trayTop + trayH - 1);

        // note-mark tabs: brighter colours with a 1 px gap between neighbours
        // so runs of the same colour stay countable; row 0 = A, row 1 = B
        for (int r = 0; r < rows; r++) {
            int rowTop = topTop + r * (tabH + rowGap);
            byte[] colors = r == 0 ? marks.color : marks.colorB;
            for (int n = 0; n < 128; n++) {
                Color mc = markColor(colors[n]);
                if (mc == null) continue;
                int px = xFor(n), pw = view.cell - 1;
                gr.setColor(mc);
                gr.fillRect(px, rowTop, pw, tabH);
                gr.setColor(mc.equals(Color.BLACK) ? new Color(0x9A9A9A) : mc.darker());
                gr.drawRect(px, rowTop, pw - 1, tabH - 1);
            }
        }
        // row labels A/B in the left margin while the second row is shown
        if (secondRow) {
            Font rowFont = new Font("SansSerif", Font.BOLD,
                    Math.max(10, Math.min(12, tabH)));
            FontMetrics rfm = gr.getFontMetrics(rowFont);
            gr.setFont(rowFont);
            gr.setColor(new Color(0x505050));
            for (int r = 0; r < 2; r++) {
                int rowTop = topTop + r * (tabH + rowGap);
                int ty = rowTop + (tabH - rfm.getHeight()) / 2 + rfm.getAscent();
                gr.drawString(r == 0 ? "A" : "B", 4, ty);
            }
        }
        // outline the hovered tab while editing
        if (marksMode && hoverCol >= 0 && hoverRow >= 0) {
            int rowTop = topTop + hoverRow * (tabH + rowGap);
            gr.setColor(new Color(0xFF8C00));
            gr.setStroke(new java.awt.BasicStroke(1.6f));
            gr.drawRect(xFor(hoverCol) - 1, rowTop - 1, view.cell, tabH + 1);
            gr.setStroke(new java.awt.BasicStroke(1f));
        }
        // brief halo around the tab just changed
        if (marksMode && flashCol >= 0 && flashRow >= 0) {
            int rowTop = topTop + flashRow * (tabH + rowGap);
            gr.setColor(new Color(0xFFD000));
            gr.setStroke(new java.awt.BasicStroke(2.4f));
            gr.drawRect(xFor(flashCol) - 2, rowTop - 2, view.cell + 2, tabH + 4);
            gr.setStroke(new java.awt.BasicStroke(1f));
        }
        // keyboard strip (white/black piano style)
        int inset = Math.max(1, view.keyH / 12);
        for (int n = 0; n < 128; n++) {
            int mm = n % 12;
            boolean black = (mm == 1 || mm == 3 || mm == 6 || mm == 8 || mm == 10);
            if (black) {
                gr.setColor(new Color(0x1A1A1A));
                gr.fillRect(xFor(n), baseline + inset, view.cell, view.keyH - inset);
            } else {
                gr.setColor(Color.WHITE);
                gr.fillRect(xFor(n), baseline, view.cell, view.keyH);
            }
        }
        gr.setColor(new Color(0x202020));
        gr.drawLine(RollView.MARGIN, baseline, RollView.MARGIN + 128 * view.cell, baseline);
        gr.drawLine(RollView.MARGIN, baseline + view.keyH, RollView.MARGIN + 128 * view.cell, baseline + view.keyH);
        for (int n = 0; n < 128; n += 12) {
            gr.drawLine(xFor(n), baseline + 1, xFor(n), baseline + view.keyH - 1);
        }
        // close the keyboard at the right edge, like the left octave outline
        gr.drawLine(rollW(), baseline + 1, rollW(), baseline + view.keyH - 1);
        // percussion picker highlight column
        if (highlighted >= 0) {
            gr.setColor(new Color(255, 0, 0, 60));
            gr.fillRect(xFor(highlighted), 0, view.cell, topH());
        }
        // labels last, nothing crosses them
        gr.setFont(labelFont);
        gr.setColor(new Color(0x383838));
        for (int n = 0; n < 128; n += 12) {
            gr.drawString("C" + (n / 12 - 1), xFor(n) + 3, labelFm.getAscent() + 1);
        }
        // note-marks hover chip
        if (marksMode && !hoverText.isEmpty() && mx >= 0 && my >= 0) {
            gr.setFont(new Font("SansSerif", Font.BOLD, 13));
            FontMetrics fm = gr.getFontMetrics();
            int w = fm.stringWidth(hoverText) + 12;
            int h = fm.getHeight() + 8;
            int x = mx + 14, y = my + 16;
            if (x + w > getWidth() - 6) x = mx - w - 10;
            gr.setColor(new Color(30, 30, 30, 235));
            gr.fillRoundRect(x, y, w, h, 8, 8);
            gr.setColor(new Color(255, 214, 100));
            gr.drawRoundRect(x, y, w, h, 8, 8);
            gr.setColor(Color.WHITE);
            gr.drawString(hoverText, x + 6, y + fm.getAscent() + 5);
        }
    }

    /** brighter tab colours so the marks stand out on the pale paper */
    private static Color markColor(int c) {
        switch (c) {
            case NoteMarks.BLACK: return new Color(0x000000);
            case NoteMarks.RED:   return new Color(0xFF2A2A);
            case NoteMarks.GREEN: return new Color(0x2AD42A);
            case NoteMarks.BLUE:  return new Color(0x4A4AFF);
            default: return null;
        }
    }

    private void doPress(MouseEvent e) {
        requestFocusInWindow();
        int x = e.getX(), y = e.getY();
        if (x < RollView.MARGIN || x >= rollW()) return;
        if (marksMode) {
            int row = secondRow ? rowAtY(y) : 0;
            if (row < 0) return;
            int col = noteAtX(x);
            listener.noteMarkClicked(col, row);
            flashCol = col;
            flashRow = row;
            if (flashTimer != null) flashTimer.stop();
            flashTimer = new Timer(400, ev -> {
                flashCol = -1;
                flashRow = -1;
                repaint();
            });
            flashTimer.setRepeats(false);
            flashTimer.start();
            repaint();
            return;
        }
        int note = noteAtX(x);
        if (e.isControlDown()) {
            for (Note n : song.notes)
                if (n.note == note && n.enabled) n.selected = !n.selected;
        } else {
            song.clearSelection();
            for (Note n : song.notes)
                if (n.note == note && n.enabled) n.selected = true;
        }
        listener.selectionChanged();
    }

    private void doMove(MouseEvent e) {
        mx = e.getX();
        my = e.getY();
        String h = "";
        int col = -1, row = -1;
        if (marksMode && mx >= RollView.MARGIN && mx < rollW()) {
            row = secondRow ? rowAtY(my) : 0;
            if (row >= 0) {
                col = noteAtX(mx);
                int next = (colorsFor(row)[col] + 1) % 5;
                h = (secondRow ? "row " + (row == 0 ? "A" : "B") + " \u00b7 " : "")
                        + String.format("%s  note %d (0x%02X): %s tab \u2013 click to change",
                        NoteName2.name(col), col, col, NoteMarks.COLOR_NAMES[next]);
                if (lastHoverNote != col) {
                    lastHoverNote = col;
                    listener.pointerHover(col, 0);
                }
            }
        }
        if (col < 0 && lastHoverNote != -2) {
            lastHoverNote = -2;
            listener.pointerHover(-1, 0);
        }
        if (hoverCol != col || hoverRow != row) {
            hoverCol = col;
            hoverRow = row;
        }
        if (!h.equals(hoverText)) {
            hoverText = h;
            listener.hover(h);
        }
        repaint();
    }

    private void clearHover() {
        if (!hoverText.isEmpty()) {
            hoverText = "";
            listener.hover("");
        }
        if (lastHoverNote != -2) {
            lastHoverNote = -2;
            listener.pointerHover(-1, 0);
        }
        hoverCol = hoverRow = -1;
        mx = my = -1;
        repaint();
    }
}
