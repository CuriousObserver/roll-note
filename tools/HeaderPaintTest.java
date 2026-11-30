import rollnote.core.NoteMarks;
import rollnote.core.Song;
import rollnote.ui.HeaderView;
import rollnote.ui.RollView;

import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicInteger;

/** Paint-level checks for the note-mark tab band (tray, gaps, edges, flash). */
public class HeaderPaintTest {
    static int fails = 0;
    static final int CELL = 7;
    static int tabH, tabTop;

    public static void main(String[] a) throws Exception {
        SwingUtilities.invokeAndWait(HeaderPaintTest::run);
        System.out.println(fails == 0 ? "HEADER PAINT CHECKS PASSED" : fails + " CHECKS FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static int xFor(int n) { return RollView.MARGIN + n * CELL; }

    static void run() {
        Song s = new Song();
        s.division = 240;
        AtomicInteger clicked = new AtomicInteger(-1);
        AtomicInteger clickedRow = new AtomicInteger(-1);
        RollView.Listener listener = new RollView.Listener() {
            @Override public void pushUndo() {}
            @Override public void changed() {}
            @Override public void hover(String st) {}
            @Override public void pointerHover(int note, long tick) {}
            @Override public void markerChanged(long tick) {}
            @Override public void noteMarkClicked(int note, int row) {
                clicked.set(note);
                clickedRow.set(row);
            }
            @Override public void loopChanged(long start, long end) {}
        };
        RollView v = new RollView(s, listener);
        v.cell = CELL;
        v.keyH = 26;

        NoteMarks marks = new NoteMarks();
        marks.color[60] = NoteMarks.BLACK;
        marks.color[61] = NoteMarks.RED;
        marks.color[62] = NoteMarks.GREEN;
        marks.color[63] = NoteMarks.BLUE;

        HeaderView h = new HeaderView(v, s, marks, listener);
        h.setSize(h.getPreferredSize());
        tabH = Math.max(10, Math.min(16, CELL * 3 / 2));
        tabTop = RollView.HIST_H - tabH - 2;

        BufferedImage img = paint(h);

        Color tray = new Color(0xE7E7DD), border = new Color(0xB8B8AC);
        // the band's pale tray and its top/bottom hairlines
        check("tray fill", img.getRGB(xFor(70), tabTop + 4) == tray.getRGB());
        check("tray top border", img.getRGB(xFor(70), tabTop - 1) == border.getRGB());
        check("tray bottom border", img.getRGB(xFor(70), tabTop + tabH) == border.getRGB());

        // tabs: black, then red/green/blue neighbours
        check("black tab fill", img.getRGB(xFor(60) + 2, tabTop + 2) == Color.BLACK.getRGB());
        check("black tab has no notch",
                img.getRGB(xFor(60) + 2, tabTop + tabH / 2) == Color.BLACK.getRGB());
        check("red tab", img.getRGB(xFor(61) + 2, tabTop + 4) == new Color(0xFF2A2A).getRGB());
        check("green tab", img.getRGB(xFor(62) + 2, tabTop + 4) == new Color(0x2AD42A).getRGB());
        check("blue tab", img.getRGB(xFor(63) + 2, tabTop + 4) == new Color(0x4A4AFF).getRGB());
        // a 1 px tray gap separates neighbouring tabs
        check("gap between tabs", img.getRGB(xFor(60) + CELL - 1, tabTop + 4) == tray.getRGB());
        check("gap before next tab", img.getRGB(xFor(61) - 1, tabTop + 4) == tray.getRGB());
        // right edge outline closes the tray and the keyboard; the lane grid
        // continues above the tabs as well
        int right = RollView.MARGIN + 128 * CELL;
        check("right lane line above tabs",
                img.getRGB(right, 100) == new Color(0xD0D0D0).getRGB());
        check("tray reaches keyboard outline",
                img.getRGB(right, tabTop + 4) == tray.getRGB());
        check("tray top border reaches right edge",
                img.getRGB(right, tabTop - 1) == border.getRGB());
        check("right edge at keyboard",
                img.getRGB(right, RollView.HIST_H + 2) == new Color(0x202020).getRGB());
        check("right edge at keyboard bottom",
                img.getRGB(right, RollView.HIST_H + v.keyH - 1) == new Color(0x202020).getRGB());

        // a click flashes a yellow halo around that tab
        h.setMarksMode(true);
        int mx = xFor(63) + CELL / 2, my = tabTop + tabH / 2;
        h.dispatchEvent(new MouseEvent(h, MouseEvent.MOUSE_PRESSED,
                System.currentTimeMillis(), 0, mx, my, 1, false));
        check("click reported the note", clicked.get() == 63);
        check("click reported row A", clickedRow.get() == 0);
        BufferedImage flash = paint(h);
        int yellow = 0;
        for (int x = xFor(63) - 5; x <= xFor(63) + CELL + 5; x++)
            for (int y = tabTop - 5; y <= tabTop + tabH + 5; y++) {
                Color c = new Color(flash.getRGB(x, y));
                if (c.getRed() > 235 && c.getGreen() > 185 && c.getGreen() < 225 && c.getBlue() < 40)
                    yellow++;
            }
        check("changed tab flashes yellow", yellow > 10);

        // ---- optional second row: A (original) on top, B below ----
        marks.colorB[64] = NoteMarks.GREEN;
        marks.colorB[65] = NoteMarks.BLUE;
        h.setSecondRow(true);
        BufferedImage two = paint(h);
        int rowGap = 2;
        int bottomTop = RollView.HIST_H - tabH - 2;
        int topTop = bottomTop - (tabH + rowGap);
        int trayTop2 = topTop - 1;
        int trayH2 = 2 * tabH + rowGap + 2;

        check("row A drawn above", two.getRGB(xFor(60) + 2, topTop + 4) == Color.BLACK.getRGB());
        check("row B green tab", two.getRGB(xFor(64) + 2, bottomTop + 4)
                == new Color(0x2AD42A).getRGB());
        check("row B blue tab", two.getRGB(xFor(65) + 2, bottomTop + 4)
                == new Color(0x4A4AFF).getRGB());
        check("row A absent in B row", two.getRGB(xFor(60) + 2, bottomTop + 4) == tray.getRGB());
        check("row B absent in A row", two.getRGB(xFor(64) + 2, topTop + 4) == tray.getRGB());
        check("two-row tray top", two.getRGB(xFor(70), trayTop2) == border.getRGB());
        check("two-row tray bottom", two.getRGB(xFor(70), trayTop2 + trayH2 - 1)
                == border.getRGB());
        check("two-row tray reaches right",
                two.getRGB(right, topTop + 4) == tray.getRGB()
                && two.getRGB(right, bottomTop + 4) == tray.getRGB());

        boolean labelA = false, labelB = false;
        for (int x = 0; x < RollView.MARGIN; x++) {
            for (int y = topTop; y < topTop + tabH; y++) {
                Color c = new Color(two.getRGB(x, y));
                if (c.getRed() == 0x50 && c.getGreen() == 0x50 && c.getBlue() == 0x50) labelA = true;
            }
            for (int y = bottomTop; y < bottomTop + tabH; y++) {
                Color c = new Color(two.getRGB(x, y));
                if (c.getRed() == 0x50 && c.getGreen() == 0x50 && c.getBlue() == 0x50) labelB = true;
            }
        }
        check("row labels A and B", labelA && labelB);

        // clicks pick the row they land on, and flash only that row
        clicked.set(-1);
        clickedRow.set(-1);
        h.dispatchEvent(new MouseEvent(h, MouseEvent.MOUSE_PRESSED,
                System.currentTimeMillis(), 0, xFor(64) + CELL / 2,
                bottomTop + tabH / 2, 1, false));
        check("row B click reports B", clicked.get() == 64 && clickedRow.get() == 1);
        BufferedImage flashB = paint(h);
        int yellowB = 0;
        for (int x = xFor(64) - 5; x <= xFor(64) + CELL + 5; x++)
            for (int y = bottomTop - 5; y <= bottomTop + tabH + 5; y++) {
                Color c = new Color(flashB.getRGB(x, y));
                if (c.getRed() > 235 && c.getGreen() > 185 && c.getGreen() < 225 && c.getBlue() < 40)
                    yellowB++;
            }
        check("row B flashes its own tab", yellowB > 10);

        clicked.set(-1);
        clickedRow.set(-1);
        h.dispatchEvent(new MouseEvent(h, MouseEvent.MOUSE_PRESSED,
                System.currentTimeMillis(), 0, xFor(60) + CELL / 2,
                topTop + tabH / 2, 1, false));
        check("row A click reports A", clicked.get() == 60 && clickedRow.get() == 0);
    }

    static BufferedImage paint(HeaderView h) {
        BufferedImage img = new BufferedImage(h.getWidth(), h.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        h.paint(g);
        g.dispose();
        return img;
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + what);
        if (!ok) fails++;
    }
}
