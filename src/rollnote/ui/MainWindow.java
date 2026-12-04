package rollnote.ui;

import rollnote.core.CtrlEvent;
import rollnote.core.MetaEvent;
import rollnote.core.Note;
import rollnote.core.NoteMarks;
import rollnote.core.Smf;
import rollnote.core.Song;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.Scrollable;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.InputMap;

/** Main application window, organised like the original Rollook form. */
public class MainWindow extends JFrame implements RollView.Listener {
    private static final long serialVersionUID = 1L;
    private Song song = new Song();
    private Path currentFile;
    private boolean dirty = false;

    // note marks (coloured tabs above the keyboard), original rollnot.txt format
    private final NoteMarks marks = new NoteMarks();
    private final RollView view = new RollView(song, this);
    private final HeaderView header = new HeaderView(view, song, marks, this);
    private final Player player = new Player(new Player.Listener() {
        @Override public void playTick(long t) {
            view.setPlayTick(t);
            debug("playTick " + t);
            if (t > viewTopVisible() - 1) ensureVisible(t);
        }
        @Override public void stopped() { view.clearPlayTick(); updateStatus(); }
    });

    // undo history
    private final ArrayDeque<Song> undoStack = new ArrayDeque<>();
    private final ArrayDeque<Song> redoStack = new ArrayDeque<>();

    // clipboard: notes only, plus the oldest start time (paste origin)
    private List<Note> clipboard = new ArrayList<>();
    private long clipboardOrigin = 0;

    // ---- widgets
    private final JLabel fileLabel = new JLabel(" ");
    private final JLabel status = new JLabel(" ");
    private final JLabel markerLabel = new JLabel("marker 0:0:0");
    private final JLabel pointerLabel = new JLabel(" ");
    {   // big, hard to miss note readout
        pointerLabel.setFont(pointerLabel.getFont().deriveFont(Font.BOLD, 14f));
        pointerLabel.setForeground(new Color(0x1040A0));
        pointerLabel.setBorder(BorderFactory.createEmptyBorder(0, 18, 0, 6));
    }
    private final MatrixPanel matrix = new MatrixPanel();
    private final JRadioButton radioChannel = new JRadioButton("Channel");
    private final JRadioButton radioSequence = new JRadioButton("Sequence");
    private final JSpinner spinSeq = new JSpinner(new SpinnerNumberModel(0, 0, 255, 1));
    private final JSpinner spinChan = new JSpinner(new SpinnerNumberModel(0, 0, 15, 1));
    private final JSpinner spinVel = new JSpinner(new SpinnerNumberModel(64, 0, 127, 1));
    private final JSpinner spinDur = new JSpinner(new SpinnerNumberModel(120, 1, 1_000_000, 1));
    private final JSpinner spinDurPct = new JSpinner(new SpinnerNumberModel(100, 1, 1000, 1));
    private final JSpinner spinTrans = new JSpinner(new SpinnerNumberModel(0, -127, 127, 1));
    private final JCheckBox pen = new JCheckBox("Pen");
    private final JButton playButton = new JButton("Play");
    private final JButton stopButton = new JButton("Stop");
    private final JCheckBox loopBox = new JCheckBox("Loop");
    private final JButton clearLoopButton = new JButton("Clear");
    private int lastSaveFmt = -1;          // format/options chosen in Save As
    private boolean lastSaveZero, lastSaveByChan;
    private final JRadioButton speed1 = new JRadioButton("1x");
    private final JRadioButton speedHalf = new JRadioButton("1/2x");
    private final JRadioButton speedQuarter = new JRadioButton("1/4x");

    private final List<Dialogs.EventsDialog> eventDialogs = new ArrayList<>();
    private Path marksPath;
    private Path marksBPath;
    private boolean marksDirty;
    private boolean marksGuard;
    private boolean showSecondRow;
    private JCheckBoxMenuItem marksItem;
    private JCheckBoxMenuItem secondRowItem;
    private JPanel marksBanner;
    private JLabel marksBannerLabel;
    private byte[] marksColorBackup = new byte[128];
    private byte[] marksLineBackup = new byte[128];
    private byte[] marksColorBBackup = new byte[128];
    private static final Preferences PREFS = Preferences.userNodeForPackage(MainWindow.class);

    private static final int[] RES_DENOMS = {1, 2, 4, 8, 16, 32, 64};

    public MainWindow() {
        super("RollNote");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) { quit(); }
        });
        debug("LAF=" + UIManager.getLookAndFeel().getName()
                + " panelBg=" + Integer.toHexString(UIManager.getColor("Panel.background").getRGB() & 0xFFFFFF));

        try {
            showSecondRow = PREFS.getBoolean("secondMarkRow", false);
        } catch (Exception ignored) {
            showSecondRow = false;
        }
        header.setSecondRow(showSecondRow);

        JPanel root = new JPanel(new BorderLayout(4, 4));
        root.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        JPanel north = new JPanel();
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        north.add(buildTopRow());
        north.add(buildMarksBanner());
        root.add(north, BorderLayout.NORTH);
        JScrollPane westScroll = new JScrollPane(buildWest(),
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        westScroll.setBorder(BorderFactory.createEmptyBorder());
        westScroll.getVerticalScrollBar().setUnitIncrement(24);
        root.add(westScroll, BorderLayout.WEST);
        JScrollPane sp = new JScrollPane(view);
        sp.getVerticalScrollBar().setUnitIncrement(40);
        sp.setPreferredSize(new Dimension(view.getPreferredSize().width, 480));
        sp.setColumnHeaderView(header);           // keyboard/histogram/tabs stay pinned
        view.setOnRefit(() -> { header.revalidate(); header.repaint(); });
        root.add(sp, BorderLayout.CENTER);
        root.add(buildStatus(), BorderLayout.SOUTH);
        add(root);

        loadMarksAtStartup();

        setJMenuBar(buildMenus());
        bindKeys(root);
        setSize(1280, 900);
        setMinimumSize(new Dimension(1000, 640));
        setLocationRelativeTo(null);
        updateMatrixCount();
        updateStatus();
    }

    // ------------------------------------------------------------ left rail

    private static String marksBannerHtml(boolean twoRows) {
        String edit = twoRows
                ? "click row A or B at a note to recolour its tab."
                : "click the histogram to change a tab colour.";
        return "<html><b>Note marks editing:</b> " + edit
                + "&nbsp;&nbsp;Tabs: "
                + "<font color='#000000'>&#9608;&#9608;</font> black&nbsp; "
                + "<font color='#FF2A2A'>&#9608;&#9608;</font> red&nbsp; "
                + "<font color='#2AD42A'>&#9608;&#9608;</font> green&nbsp; "
                + "<font color='#4A4AFF'>&#9608;&#9608;</font> blue."
                + "&nbsp;&nbsp;Esc or untick the menu item to finish.</html>";
    }

    /** yellow reminder strip shown while the note-marks editing mode is on */
    private JPanel buildMarksBanner() {
        marksBanner = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 3));
        marksBanner.setBackground(new Color(0xFFF3B0));
        // one HTML label: a second component wraps in this fixed-height banner
        marksBannerLabel = new JLabel();
        marksBannerLabel.setText(marksBannerHtml(showSecondRow));
        marksBannerLabel.setFont(marksBannerLabel.getFont().deriveFont(Font.PLAIN, 12f));
        marksBanner.add(marksBannerLabel);
        marksBanner.setVisible(false);
        marksBanner.setBorder(BorderFactory.createLineBorder(new Color(0xE0C060)));
        return marksBanner;
    }

    /** sequence and channel rows side by side, with the original's Sel./active-row selector */
    private JPanel buildTopRow() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        ButtonGroup selGroup = new ButtonGroup();
        radioChannel.setSelected(true);
        selGroup.add(radioChannel);
        selGroup.add(radioSequence);
        radioChannel.addActionListener(e -> updateMatrixCount());
        radioSequence.addActionListener(e -> updateMatrixCount());
        matrix.setPreferredSize(new Dimension(656, 52));
        p.add(matrix);
        JPanel sel = new JPanel();
        sel.setLayout(new BoxLayout(sel, BoxLayout.Y_AXIS));
        sel.setBorder(BorderFactory.createTitledBorder("Active row"));
        sel.add(radioSequence);
        sel.add(radioChannel);
        p.add(sel);
        return p;
    }

    /** slim control column on the left, like the original's arrangement */
    private static final class WestPanel extends JPanel implements Scrollable {
        private static final long serialVersionUID = 1L;

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) {
            return 24;
        }
        @Override public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
            return 120;
        }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() {
            Container p = getParent();
            return p == null || getPreferredSize().height <= p.getHeight();
        }
    }

    private JPanel buildWest() {
        JPanel col = new WestPanel();
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));

        // time resolution radios: explicit rows so they never wrap/overlap
        JPanel resRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        JPanel resRow2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        JPanel resRow3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        resRow.add(new JLabel("T res"));
        ButtonGroup resGroup = new ButtonGroup();
        int resIndex = 0;
        for (int den : RES_DENOMS) {
            JRadioButton rb = new JRadioButton("1/" + den);
            rb.addActionListener(e -> applyRes(den));
            resGroup.add(rb);
            if (den == 8) { rb.setSelected(true); applyRes(8); }
            if (resIndex < 3) resRow.add(rb);
            else if (resIndex < 6) resRow2.add(rb);
            else resRow3.add(rb);
            resIndex++;
        }
        col.add(resRow);
        col.add(resRow2);
        col.add(resRow3);
        col.add(Box.createVerticalStrut(4));

        JButton pButton = new JButton("P  Percussions");
        pButton.setToolTipText("Percussion names (channel 9)");
        pButton.addActionListener(e -> Dialogs.showPercussionPicker(MainWindow.this,
                note -> header.highlightNote(note)));
        JPanel pRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        pRow.add(pButton);
        col.add(pRow);
        col.add(Box.createVerticalStrut(6));

        // big operation buttons with their spin boxes
        col.add(buildOpRow("Seq", spinSeq, e -> bulkOp(op -> op.track = spinSeqInt())));
        col.add(buildOpRow("Channel", spinChan, e -> bulkOp(op -> op.channel = spinChanInt())));
        col.add(buildOpRow("Velocity", spinVel, e -> bulkOp(op -> op.velocity = spinVelInt())));
        // duration preset: length of notes inserted with the pen
        JPanel penDurRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 1));
        penDurRow.add(makeBig("Dur"));
        penDurRow.add(Box.createHorizontalStrut(2));
        spinDur.setPreferredSize(new Dimension(90, spinDur.getPreferredSize().height));
        penDurRow.add(spinDur);
        penDurRow.add(new JLabel(" ticks"));
        col.add(penDurRow);

        JPanel durRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 1));
        durRow.add(makeBig("Duration %"));
        durRow.add(Box.createHorizontalStrut(2));
        durRow.add(spinDurPct);
        JButton scaleBtn = new JButton("Scale");
        scaleBtn.addActionListener(e -> bulkOp(op -> {
            double f = ((Number) spinDurPct.getValue()).doubleValue() / 100.0;
            op.dur = Math.max(1, Math.round(op.dur * f));
        }));
        col.add(durRow);
        JPanel scaleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 1));
        scaleRow.add(scaleBtn);
        col.add(scaleRow);

        JPanel trRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 1));
        trRow.add(makeBig("Transpose"));
        trRow.add(Box.createHorizontalStrut(2));
        trRow.add(spinTrans);
        JButton trApp = new JButton("Apply");
        trApp.addActionListener(e -> bulkOp(op -> {
            op.note = Math.max(0, Math.min(127, op.note + spinTransInt()));
        }));
        col.add(trRow);
        JPanel applyRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 1));
        applyRow.add(trApp);
        col.add(applyRow);
        col.add(Box.createVerticalStrut(6));

        // transport + tools, split into rows that each fit the left column
        JButton zero = new JButton("0");
        zero.setToolTipText("Scroll to start");
        zero.addActionListener(e -> scrollToStart());
        JButton minus = new JButton("Zoom -");
        minus.addActionListener(e -> view.zoom(0.7));
        JButton plus = new JButton("Zoom +");
        plus.addActionListener(e -> view.zoom(1.45));
        pen.addActionListener(e -> {
            view.setPenMode(pen.isSelected());
            view.setInsertDefaults(spinChanInt(), spinSeqInt(), spinVelInt(), spinDurLong());
        });
        playButton.addActionListener(e -> play());
        stopButton.addActionListener(e -> player.stop());
        ButtonGroup sp = new ButtonGroup();
        sp.add(speed1); sp.add(speedHalf); sp.add(speedQuarter);
        speed1.setSelected(true);

        JPanel speedRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1));
        speedRow.add(new JLabel("Speed"));
        speedRow.add(speed1);
        speedRow.add(speedHalf);
        speedRow.add(speedQuarter);
        col.add(speedRow);

        JPanel transportRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1));
        transportRow.add(playButton);
        transportRow.add(stopButton);
        col.add(transportRow);

        JPanel toolsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1));
        toolsRow.add(pen);
        toolsRow.add(Box.createHorizontalStrut(8));
        toolsRow.add(zero);
        col.add(toolsRow);

        JPanel zoomRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1));
        zoomRow.add(minus);
        zoomRow.add(plus);
        col.add(zoomRow);

        JPanel loopRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1));
        loopBox.setToolTipText("Loop playback: with Loop on, drag in the white time bar"
                + " to set the range");
        loopBox.addActionListener(e -> loopToggled());
        clearLoopButton.setToolTipText("Clear the loop range");
        clearLoopButton.setEnabled(false);
        clearLoopButton.addActionListener(e -> clearLoopRange());
        loopRow.add(loopBox);
        loopRow.add(clearLoopButton);
        col.add(loopRow);
        col.add(Box.createVerticalGlue());
        Dimension pref = col.getPreferredSize();
        col.setPreferredSize(new Dimension(212, pref.height));
        return col;
    }

    private JPanel buildOpRow(String name, JSpinner spin, java.awt.event.ActionListener act) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 1));
        JButton b = makeBig(name);
        b.addActionListener(act);
        p.add(b);
        p.add(Box.createHorizontalStrut(2));
        p.add(spin);
        return p;
    }

    private JButton makeBig(String s) {
        JButton b = new JButton(s);
        b.setFont(b.getFont().deriveFont(Font.BOLD));
        return b;
    }

    private JPanel buildStatus() {
        JPanel p = new JPanel(new BorderLayout());
        fileLabel.setFont(fileLabel.getFont().deriveFont(Font.PLAIN, 11f));
        p.add(fileLabel, BorderLayout.WEST);
        p.add(status, BorderLayout.CENTER);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.add(markerLabel);
        right.add(pointerLabel);
        p.add(right, BorderLayout.EAST);
        return p;
    }

    // ------------------------------------------------------------ menus

    private JMenuBar buildMenus() {
        JMenuBar bar = new JMenuBar();

        JMenu file = new JMenu("File");
        file.add(mi("Open...", KeyEvent.VK_O, InputEvent.CTRL_DOWN_MASK, e -> open()));
        file.add(mi("Save", KeyEvent.VK_S, InputEvent.CTRL_DOWN_MASK, e -> save()));
        file.add(mi("Save As...", 0, 0, e -> saveAs()));
        file.addSeparator();
        file.add(mi("Print", 0, 0, e -> JOptionPane.showMessageDialog(this,
                "Template printouts are not part of this re-implementation.")));
        file.addSeparator();
        file.add(mi("Exit", KeyEvent.VK_Q, InputEvent.CTRL_DOWN_MASK, e -> quit()));
        bar.add(file);

        JMenu edit = new JMenu("Edit");
        edit.add(mi("Undo", KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK, e -> undo()));
        edit.add(mi("Redo", KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK, e -> redo()));
        edit.addSeparator();
        edit.add(mi("Cut", KeyEvent.VK_X, InputEvent.CTRL_DOWN_MASK, e -> cut()));
        edit.add(mi("Copy", KeyEvent.VK_C, InputEvent.CTRL_DOWN_MASK, e -> copy()));
        edit.add(mi("Paste", KeyEvent.VK_V, InputEvent.CTRL_DOWN_MASK, e -> paste()));
        edit.addSeparator();
        edit.add(mi("Select all enabled", 0, 0, e -> selectAllEnabled()));
        edit.add(mi("Clear selection", 0, 0, e -> { song.clearSelection(); selectionChanged(); }));
        bar.add(edit);

        JMenu tools = new JMenu("Tools");
        tools.add(mi("Event lists...", 0, 0, e -> {
            Dialogs.EventsDialog d = Dialogs.showEventLists(this, () -> song,
                    new Dialogs.EditCallback() {
                        @Override public void pushUndo() { MainWindow.this.snapshotUndo(); }
                        @Override public void changed() { MainWindow.this.changed(); }
                    });
            d.setOnClosed(() -> eventDialogs.remove(d));
            eventDialogs.add(d);
        }));
        tools.add(mi("Percussion names...", 0, 0, e -> Dialogs.showPercussionPicker(this,
                note -> header.highlightNote(note))));
        tools.addSeparator();
        marksItem = new JCheckBoxMenuItem("Note marks (edit tabs)");
        marksItem.addItemListener(e -> marksToggled());
        tools.add(marksItem);
        secondRowItem = new JCheckBoxMenuItem("Second note-mark row (B)");
        secondRowItem.setSelected(showSecondRow);
        secondRowItem.addItemListener(e -> secondRowToggled());
        tools.add(secondRowItem);
        bar.add(tools);

        JMenu help = new JMenu("Help");
        help.add(mi("User Guide...", 0, 0, e -> showHelpDialog()));
        help.add(mi("About", 0, 0, e -> JOptionPane.showMessageDialog(this,
                "RollNote\n"
                + "A modern piano-roll style MIDI editor.\n\n"
                + "Forthrightly inspired by ROLLOOK (2002) by Johan Liljencrants;\n"
                + "we keep its look and editing model so longtime users feel at home.")));
        bar.add(help);
        return bar;
    }

    /** bundled plain-text user guide, shown in a scrollable window */
    private void showHelpDialog() {
        String text;
        try (java.io.InputStream in = MainWindow.class.getResourceAsStream("/rollnote/help.txt")) {
            if (in == null) throw new java.io.IOException("help.txt not found");
            text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ex) {
            text = "Help text is missing from this installation.\n\n"
                    + "See docs/USER_GUIDE.md in the project sources.";
        }
        javax.swing.JTextArea ta = new javax.swing.JTextArea(text, 28, 86);
        ta.setEditable(false);
        ta.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        ta.setCaretPosition(0);
        javax.swing.JDialog d = new javax.swing.JDialog(this, "RollNote - User Guide", false);
        d.setLayout(new BorderLayout());
        d.add(new JScrollPane(ta), BorderLayout.CENTER);
        JButton close = new JButton("Close");
        close.addActionListener(e -> d.dispose());
        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        south.add(close);
        d.add(south, BorderLayout.SOUTH);
        d.setSize(760, 640);
        d.setLocationRelativeTo(this);
        d.setVisible(true);
    }

    private JMenuItem mi(String name, int key, int mod, java.awt.event.ActionListener a) {
        JMenuItem m = new JMenuItem(name);
        if (key != 0) m.setAccelerator(KeyStroke.getKeyStroke(key, mod));
        m.addActionListener(a);
        return m;
    }

    private void bindKeys(JPanel root) {
        InputMap im = root.getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = root.getActionMap();
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "cut");
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "esc");
        am.put("cut", new AbstractAction() { public void actionPerformed(ActionEvent e) { cut(); } });
        am.put("esc", new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if (marksItem.isSelected()) marksItem.setSelected(false);   // finish note-marks editing
                else view.cancelGesture();
            }
        });
    }

    // ------------------------------------------------------------ matrix

    /** Sequence row above, channel row below; the radios choose the active row. */
    private final class MatrixPanel extends JPanel {
        private static final long serialVersionUID = 1L;
        private static final int CELL_W = 38, ROW_H = 24;
        private static final int HEADER_W = 40, ROWS_Y = 2, N = 16;
        private final Color[] colors = {Color.GRAY, Color.BLACK, Color.RED};

        MatrixPanel() {
            setToolTipText("Click a square: enabled -> selected -> disabled -> enabled"
                    + "   (top row: sequences, bottom row: channels)");
            setBackground(Color.WHITE);
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                    // explicit bounds: integer division truncates toward zero,
                    // so clicks left of the first square must not map to cell 0
                    if (e.getX() < HEADER_W || e.getY() < ROWS_Y) return;
                    int row = (e.getY() - ROWS_Y) / ROW_H;
                    if (row > 1) return;
                    boolean channel = row == 1;
                    int cell = (e.getX() - HEADER_W) / CELL_W;
                    if (cell >= N) return;
                    if (!channel && cell >= Math.min(N, Math.max(1, song.trackCount())))
                        return;                     // no such sequence
                    if (channel) radioChannel.setSelected(true);
                    else radioSequence.setSelected(true);
                    cycle(channel, cell);
                }
            });
        }

        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, getWidth(), getHeight());

            // pale green strip behind the active row
            int activeRow = radioChannel.isSelected() ? 1 : 0;
            int stripX = HEADER_W - 2, stripW = N * CELL_W + 2;
            int activeY = ROWS_Y + activeRow * ROW_H;
            g.setColor(new Color(0xE6F5E6));
            g.fillRect(stripX, activeY, stripW, ROW_H);
            g.setColor(new Color(0x9BCF9B));
            g.drawRect(stripX, activeY, stripW - 1, ROW_H - 1);

            Font headerFont = getFont().deriveFont(Font.BOLD, 11f);
            FontMetrics hfm = g.getFontMetrics(headerFont);
            Font cellFont = getFont().deriveFont(Font.PLAIN, 12f);
            FontMetrics cfm = g.getFontMetrics(cellFont);
            int tracks = Math.min(N, Math.max(1, song.trackCount()));
            for (int r = 0; r < 2; r++) {
                boolean channel = r == 1;
                int rowTop = ROWS_Y + r * ROW_H;
                g.setFont(headerFont);
                g.setColor(new Color(0x303030));
                g.drawString(channel ? "Chan" : "Seq", 4,
                        rowTop + (ROW_H + hfm.getAscent() - hfm.getDescent()) / 2);
                g.setFont(cellFont);
                for (int i = 0; i < N; i++) {
                    int x = HEADER_W + i * CELL_W, y = rowTop + 3;
                    if (!channel && i >= tracks) {   // no such sequence
                        g.setColor(Color.WHITE);
                        g.fillRect(x, y, 32, 18);
                        g.setColor(new Color(0xD8D8D8));
                        g.drawRect(x, y, 32, 18);
                        continue;
                    }
                    g.setColor(cellColor(channel, i));
                    g.fillRect(x, y, 32, 18);
                    g.setColor(Color.BLACK);
                    g.drawRect(x, y, 32, 18);
                    String label = channel
                            ? Integer.toHexString(i).toUpperCase()
                            : Integer.toString(i);
                    g.setColor(Color.WHITE);
                    g.drawString(label, x + (32 - cfm.stringWidth(label)) / 2, y + 14);
                }
            }
        }

        private Color cellColor(boolean channel, int i) {
            boolean anySel = false, anyEn = false;
            for (Note n : song.notes) {
                if (member(n, channel, i)) {
                    if (n.selected) anySel = true;
                    if (n.enabled) anyEn = true;
                }
            }
            if (anySel) return colors[2];
            if (!anyEn) return colors[0];
            return colors[1];
        }

        private boolean member(Note n, boolean channel, int i) {
            return channel ? n.channel == i : n.track == i;
        }

        private void cycle(boolean channel, int i) {
            boolean any = false, anySel = false, anyEn = false;
            for (Note n : song.notes)
                if (member(n, channel, i)) {
                    any = true;
                    if (n.selected) anySel = true;
                    if (n.enabled) anyEn = true;
                }
            if (!any) return;                      // empty cell: no dirty/undo entry
            // selection-only transitions (enabled -> selected) are not undoable,
            // like note clicks; disabling/enabling changes the note state
            if (anySel || !anyEn) snapshotUndo();
            if (anySel) {                       // selected -> disabled
                for (Note n : song.notes)
                    if (member(n, channel, i)) { n.selected = false; n.enabled = false; }
            } else if (!anyEn) {                // disabled -> enabled
                for (Note n : song.notes)
                    if (member(n, channel, i)) n.enabled = true;
            } else {                            // enabled -> selected
                for (Note n : song.notes)
                    if (member(n, channel, i) && n.enabled) n.selected = true;
                selectionChanged();             // selection-only: no undo/dirty
                return;
            }
            changed();
        }
    }

    private void updateMatrixCount() {
        // both rows are always visible; the radios choose which one is active
        matrix.repaint();
    }

    private int spinChanInt() { return ((Number) spinChan.getValue()).intValue(); }
    private int spinSeqInt() { return ((Number) spinSeq.getValue()).intValue(); }
    private int spinVelInt() { return ((Number) spinVel.getValue()).intValue(); }
    private int spinTransInt() { return ((Number) spinTrans.getValue()).intValue(); }
    private long spinDurLong() { return ((Number) spinDur.getValue()).longValue(); }

    private void applyRes(int denom) {
        view.setQuantRes(Math.max(1, song.division / denom));
    }

    // ------------------------------------------------------------ ops

    private void bulkOp(java.util.function.Consumer<Note> op) {
        if (song.countSelectedNotes() == 0) {
            statusMessage("no notes selected");
            return;
        }
        snapshotUndo();
        for (Note n : song.notes) if (n.selected) op.accept(n);
        changed();
    }

    private static final boolean DEBUG = Boolean.getBoolean("rollnote.debug");

    private void debug(String s) { if (DEBUG) System.out.println("[dbg] " + s); }

    private void cut() {
        int n = song.countSelectedNotes();
        if (n == 0) return;
        debug("cut n=" + n);
        if (n > 2900)
            JOptionPane.showMessageDialog(this,
                    "More than ~2900 events selected: the operation cannot be undone.");
        else
            snapshotUndo();
        clipboard = new ArrayList<>();
        clipboardOrigin = Long.MAX_VALUE;
        List<Note> rem = new ArrayList<>();
        for (Note x : song.notes)
            if (x.selected) {
                clipboard.add(x.copy());
                clipboardOrigin = Math.min(clipboardOrigin, x.start);
                rem.add(x);
            }
        song.notes.removeAll(rem);
        changed();
        statusMessage("cut " + n + " note" + (n == 1 ? "" : "s"));
    }

    private void copy() {
        int n = song.countSelectedNotes();
        if (n == 0) return;
        clipboard = new ArrayList<>();
        clipboardOrigin = Long.MAX_VALUE;
        for (Note x : song.notes)
            if (x.selected) {
                clipboard.add(x.copy());
                clipboardOrigin = Math.min(clipboardOrigin, x.start);
            }
        statusMessage("copied " + n + " note" + (n == 1 ? "" : "s"));
    }

    private void paste() {
        if (clipboard.isEmpty()) return;
        if (clipboard.size() > 2900)
            JOptionPane.showMessageDialog(this, "Clipboard too large to be undone.");
        else
            snapshotUndo();
        song.clearSelection();
        long t0 = view.getMarker();
        for (Note c : clipboard) {
            Note n = c.copy();
            n.start = Math.max(0, t0 + (c.start - clipboardOrigin));
            n.selected = true;
            n.enabled = true;
            song.notes.add(n);
        }
        changed();
        statusMessage("pasted " + clipboard.size() + " note" + (clipboard.size() == 1 ? "" : "s"));
    }

    private void selectAllEnabled() {
        // selection-only: not undoable, does not mark the file dirty
        for (Note n : song.notes) if (n.enabled) n.selected = true;
        selectionChanged();
    }

    void snapshotUndo() {
        undoStack.push(song.copy());
        if (undoStack.size() > 80) undoStack.removeLast();
        redoStack.clear();
    }

    private void undo() {
        if (undoStack.isEmpty()) { statusMessage("nothing to undo"); debug("undo: nothing"); return; }
        redoStack.push(song);
        song = undoStack.pop();
        applySong(false);                 // keep the marker, zoom and pen state
        dirty = true;
        refreshAll();
        debug("undo done, notes=" + song.notes.size());
        statusMessage("undo");
    }

    private void redo() {
        if (redoStack.isEmpty()) { statusMessage("nothing to redo"); return; }
        undoStack.push(song);
        song = redoStack.pop();
        applySong(false);
        dirty = true;
        refreshAll();
        debug("redo done, notes=" + song.notes.size());
        statusMessage("redo");
    }

    // ------------------------------------------------------------ files

    private void open() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Open MIDI file");
        fc.setFileFilter(new FileNameExtensionFilter("MIDI files (*.mid, *.midi)", "mid", "midi"));
        if (currentFile != null) fc.setSelectedFile(currentFile.toFile());
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        if (marksItem.isSelected() && !finishMarksEditing()) return;   // editing tabs: keep them first
        if (dirty && JOptionPane.showConfirmDialog(this,
                "Edited data has not been saved. Open another file anyway?",
                "RollNote", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION)
            return;
        Path p = fc.getSelectedFile().toPath();
        if (!Files.isReadable(p)) { error("cannot read " + p); return; }
        try {
            Song s = Smf.read(Files.readAllBytes(p));
            song = s;
            currentFile = p;
            dirty = false;
            reloadSong("");
        } catch (Exception ex) {
            error("Could not load file: " + ex.getMessage());
        }
    }

    private void reloadSong(String note) {
        resetLoop();
        undoStack.clear();
        redoStack.clear();
        lastSaveFmt = -1;                  // back to the loaded file's format
        applySong(true);
        dirty = false;
        refreshAll();
        if (currentFile != null)
            setTitle("RollNote - " + currentFile.getFileName());
        statusMessage("loaded " + song.notes.size() + " notes" + note);
    }

    /** switch to the current song object without touching undo/redo history */
    private void applySong(boolean resetView) {
        view.setSong(song);
        header.setSong(song);
        if (resetView) {                 // new file: defaults; undo/redo keeps them
            view.setPxPerQuarter(34.0);
            view.setQuantRes(Math.max(1, song.division / 8));
            view.setMarker(0);
            pen.setSelected(false);
            view.setPenMode(false);
        }
        header.clearHighlightNote();
        player.stop();
        updateMatrixCount();
        refreshEventDialogs(true);      // row objects belong to the replaced Song
    }

    /** refresh model-derived UI without marking the file dirty */
    private void refreshAll() {
        header.refreshStats();
        matrix.repaint();
        updateStatus();
    }

    private void refreshEventDialogs(boolean force) {
        for (Dialogs.EventsDialog d : new ArrayList<>(eventDialogs)) {
            if (force) d.refreshAfterSongReplacement();
            else d.refresh();
        }
    }

    private boolean confirmOverwriteDisabled() {
        if (song.countEnabledNotes() == song.notes.size()) return true;
        return JOptionPane.showConfirmDialog(this,
                "Disabled notes will not be included in the written file. Continue?",
                "Save", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION;
    }

    private void save() {
        if (currentFile == null) { saveAs(); return; }
        if (!confirmOverwriteDisabled()) return;
        try {
            // keep the format/options last chosen in Save As, not the loaded one
            int fmt = lastSaveFmt >= 0 ? lastSaveFmt : song.formatIn;
            byte[] b = Smf.write(song, fmt,
                    lastSaveFmt >= 0 && lastSaveZero,
                    lastSaveFmt >= 0 && lastSaveByChan);
            Files.write(currentFile, b);
            dirty = false;
            statusMessage("saved " + currentFile.getFileName());
        } catch (Exception ex) {
            error("Could not save: " + ex.getMessage());
        }
    }

    private void saveAs() {
        int opt = Dialogs.showSaveAsOptions(this);
        if (opt < 0) return;
        if (!confirmOverwriteDisabled()) return;
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Save As");
        fc.setFileFilter(new FileNameExtensionFilter("MIDI files (*.mid)", "mid"));
        if (currentFile != null) fc.setSelectedFile(currentFile.toFile());
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path p = fc.getSelectedFile().toPath();
        if (!p.toString().toLowerCase().endsWith(".mid")) p = p.resolveSibling(p.getFileName() + ".mid");
        try {
            int fmt = opt == Dialogs.F0_KEEP || opt == Dialogs.F0_ZERO ? 0 : 1;
            boolean zero = opt == Dialogs.F0_ZERO;
            boolean byChan = opt == Dialogs.F1_BY_CHAN;
            Files.write(p, Smf.write(song, fmt, zero, byChan));
            currentFile = p;
            song.formatIn = fmt;
            lastSaveFmt = fmt;
            lastSaveZero = zero;
            lastSaveByChan = byChan;
            dirty = false;
            setTitle("RollNote - " + p.getFileName());
            statusMessage("saved " + p.getFileName());
        } catch (Exception ex) {
            error("Could not save: " + ex.getMessage());
        }
    }

    private void quit() {
        if (marksItem.isSelected() && !finishMarksEditing()) return;   // prompt for unsaved tabs
        if (dirty && JOptionPane.showConfirmDialog(this,
                "Edited data has not been saved. Quit anyway?",
                "RollNote", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION)
            return;
        player.stop();
        dispose();
        System.exit(0);
    }

    // ------------------------------------------------------------ playback

    private void play() {
        if (song.notes.isEmpty()) { statusMessage("nothing to play"); return; }
        double f = speedHalf.isSelected() ? 0.5 : speedQuarter.isSelected() ? 0.25 : 1.0;
        boolean looping = loopBox.isSelected() && view.hasLoop();
        long from = looping ? view.getLoopStart() : view.getMarker();
        String err = player.play(song, from, looping ? view.getLoopEnd() : -1, f);
        if (err != null) {
            error(err);
        } else if (looping) {
            statusMessage("looping " + loopRangeText());
        } else if (loopBox.isSelected()) {
            statusMessage("loop on but no range set; playing from " + song.barBeatTick(from));
        } else {
            statusMessage("playing from " + song.barBeatTick(from));
        }
    }

    private void loopToggled() {
        view.setLoopMode(loopBox.isSelected());
        if (player.isPlaying()) player.stop();
        if (loopBox.isSelected()) {
            statusMessage(view.hasLoop()
                    ? "loop " + loopRangeText()
                    : "loop on: drag in the white time bar to set the range");
        } else {
            statusMessage("loop off");
        }
    }

    private String loopRangeText() {
        return song.barBeatTick(view.getLoopStart()) + " \u2013 "
                + song.barBeatTick(view.getLoopEnd());
    }

    private void clearLoopRange() {
        if (player.isPlaying()) player.stop();
        view.clearLoop();
        clearLoopButton.setEnabled(false);
    }

    /** new file: loop ranges and mode do not carry over */
    private void resetLoop() {
        if (player.isPlaying()) player.stop();
        loopBox.setSelected(false);
        view.setLoopMode(false);
        view.clearLoop();
        clearLoopButton.setEnabled(false);
    }

    // ------------------------------------------------------------ view callbacks

    @Override public void pushUndo() { snapshotUndo(); }

    @Override public void changed() {
        dirty = true;
        header.refreshStats();
        view.revalidate();     // let the roll grow when edits extend the song
        matrix.repaint();
        updateStatus();
        refreshEventDialogs(false);
        debug("changed: notes=" + song.notes.size() + " sel=" + song.countSelectedNotes());
    }

    @Override public void selectionChanged() {
        // selection-only: refresh the UI, keep the file clean
        header.refreshStats();
        matrix.repaint();
        updateStatus();
        refreshEventDialogs(false);
    }

    @Override public void hover(String s) { status.setText(s); }

    @Override public void pointerHover(int note, long tick) {
        debug("pointerHover note=" + note + " tick=" + tick);
        if (note < 0) {
            pointerLabel.setText(" ");
            return;
        }
        String hex = String.format("%02X", note);
        pointerLabel.setText(NoteName2.name(note) + "  note " + note + " (0x" + hex + ")");
        pointerLabel.setToolTipText("t " + song.barBeatTick(tick));
    }

    @Override public void markerChanged(long tick) {
        markerLabel.setText("marker " + song.barBeatTick(tick));
    }

    // ------------------------------------------------------------ note marks

    /** load rollnot.txt and its optional A/B sidecar, if present */
    private void loadMarksAtStartup() {
        Path p = NoteMarks.find();
        boolean aLoaded = false, bLoaded = false;
        if (p != null) {
            if (marks.load(p)) {
                marksPath = p;
                aLoaded = true;
            } else {
                statusMessage("could not read note marks from " + p);
            }
        }
        Path pb = NoteMarks.findB(p);
        if (pb != null) {
            if (marks.loadB(pb)) {
                marksBPath = pb;
                bLoaded = true;
            } else {
                statusMessage("could not read the second note-mark row from " + pb);
            }
        }
        if (aLoaded || bLoaded) {
            header.repaint();
            if (aLoaded && bLoaded) {
                statusMessage("note marks loaded from " + p + " and " + pb);
            } else if (aLoaded) {
                statusMessage("note marks loaded from " + p);
            } else {
                statusMessage("second note-mark row loaded from " + pb);
            }
        }
    }

    private Path marksTargetPath() {
        return marksPath != null ? marksPath : NoteMarks.defaultPath();
    }

    private Path marksBTargetPath() {
        if (marksBPath != null) return marksBPath;
        return marksTargetPath().toAbsolutePath().resolveSibling(NoteMarks.B_FILE);
    }

    /** show/hide the optional second row; remembered between sessions */
    private void secondRowToggled() {
        showSecondRow = secondRowItem.isSelected();
        try {
            PREFS.putBoolean("secondMarkRow", showSecondRow);
        } catch (Exception ignored) {
            // still works for this session
        }
        header.setSecondRow(showSecondRow);
        if (marksBannerLabel != null) {
            marksBannerLabel.setText(marksBannerHtml(showSecondRow));
            marksBanner.revalidate();
        }
        statusMessage(showSecondRow
                ? "second note-mark row (B) shown"
                : "second note-mark row hidden");
    }

    /** toggle the note-marks editing mode; prompt to save when finishing */
    private void marksToggled() {
        if (marksGuard) return;
        if (marksItem.isSelected()) {
            marksDirty = false;
            System.arraycopy(marks.color, 0, marksColorBackup, 0, 128);
            System.arraycopy(marks.line, 0, marksLineBackup, 0, 128);
            System.arraycopy(marks.colorB, 0, marksColorBBackup, 0, 128);
            view.setMarksMode(true);
            header.setMarksMode(true);
            marksBanner.setVisible(true);
            revalidate();
            statusMessage(showSecondRow
                    ? "note marks: click row A or row B at a note"
                    : "note marks: click the histogram to change a tab colour");
        } else {
            finishMarksEditing();
        }
    }

    /** leave the editing mode. Returns false when the user cancelled (still editing). */
    private boolean finishMarksEditing() {
        if (marksDirty) {
            boolean secondUsed = marks.hasSecondMarks() || marksBPath != null;
            String target = marksTargetPath().toString();
            if (secondUsed) target += "\nand\n" + marksBTargetPath();
            int r = JOptionPane.showOptionDialog(this,
                    "Save the note marks to\n" + target + " ?",
                    "Note marks", JOptionPane.YES_NO_CANCEL_OPTION,
                    JOptionPane.QUESTION_MESSAGE, null,
                    new String[]{"Save", "Discard", "Cancel"}, "Save");
            if (r == JOptionPane.CANCEL_OPTION || r == JOptionPane.CLOSED_OPTION) {
                marksGuard = true;
                marksItem.setSelected(true);
                marksGuard = false;
                return false;                  // keep editing
            }
            if (r == JOptionPane.YES_OPTION) {
                try {
                    Path p = marksTargetPath();
                    marks.save(p);
                    marksPath = p;
                    Path pb = null;
                    if (secondUsed) {
                        pb = marksBTargetPath();
                        marks.saveB(pb);
                        marksBPath = pb;
                    }
                    marksDirty = false;
                    statusMessage("note marks saved to " + p
                            + (pb != null ? " and " + pb : ""));
                } catch (Exception ex) {
                    error("Could not save note marks: " + ex.getMessage());
                    marksGuard = true;
                    marksItem.setSelected(true);
                    marksGuard = false;
                    return false;              // stay in editing so nothing is lost
                }
            } else {
                // Discard: forget the session's changes (revert to the saved state)
                System.arraycopy(marksColorBackup, 0, marks.color, 0, 128);
                System.arraycopy(marksLineBackup, 0, marks.line, 0, 128);
                System.arraycopy(marksColorBBackup, 0, marks.colorB, 0, 128);
                marksDirty = false;
                view.repaint();
            }
        }
        view.setMarksMode(false);
        header.setMarksMode(false);
        marksBanner.setVisible(false);
        revalidate();
        statusMessage("note marks editing finished");
        return true;
    }

    @Override public void loopChanged(long start, long end) {
        boolean valid = start >= 0 && end > start;
        clearLoopButton.setEnabled(valid);
        if (player.isPlaying()) player.stop();
        if (valid) statusMessage("loop " + song.barBeatTick(start) + " \u2013 "
                + song.barBeatTick(end));
        else statusMessage("loop cleared");
    }

    @Override public void noteMarkClicked(int note, int row) {
        if (row < 0 || row > 1) return;
        if (row == 1) {
            marks.cycleColorB(note);
        } else {
            marks.cycleColor(note);
        }
        marksDirty = true;
        header.repaint();
        byte[] colors = row == 0 ? marks.color : marks.colorB;
        statusMessage("row " + (row == 0 ? "A" : "B") + " \u00b7 note " + note
                + " (" + NoteName2.name(note) + "): "
                + NoteMarks.COLOR_NAMES[colors[note]] + " tab");
    }

    // ------------------------------------------------------------ misc

    private void statusMessage(String s) { status.setText(s); }

    private void updateStatus() {
        String sel = song.countSelectedNotes() > 0
                ? song.countSelectedNotes() + " selected, " : "";
        fileLabel.setText((currentFile != null ? currentFile.getFileName().toString() : "no file")
                + (dirty ? " *" : "") + "   -   " + sel + song.notes.size() + " notes, "
                + song.trackCount() + " track" + (song.trackCount() == 1 ? "" : "s"));
        view.repaint();
    }

    private long viewTopVisible() {
        // approximate the top visible tick of the viewport
        JScrollPane sp = (JScrollPane) view.getParent().getParent();
        return (long) (sp.getVerticalScrollBar().getValue()
                / Math.max(1e-9, view.pxPerTick()));
    }

    private void ensureVisible(long tick) {
        JScrollPane sp = (JScrollPane) view.getParent().getParent();
        int y = (int) (tick * view.pxPerTick());
        java.awt.Rectangle r = view.getVisibleRect();
        if (y < r.y || y > r.y + r.height - 40) {
            view.scrollRectToVisible(new java.awt.Rectangle(0, y, 1, 1));
        }
    }

    private void scrollToStart() {
        view.scrollRectToVisible(new java.awt.Rectangle(0, 0, 1, 1));
    }

    private void error(String s) {
        JOptionPane.showMessageDialog(this, s, "RollNote", JOptionPane.ERROR_MESSAGE);
    }

    public void loadInitial(Path p) {
        if (marksItem.isSelected() && !finishMarksEditing()) return;   // editing tabs: keep them first
        if (dirty && JOptionPane.showConfirmDialog(this,
                "Edited data has not been saved. Open another file anyway?",
                "RollNote", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION)
            return;
        try {
            song = Smf.read(Files.readAllBytes(p));
            currentFile = p;
            dirty = false;
            reloadSong("");
        } catch (Exception ex) {
            error("Could not load " + p + ": " + ex.getMessage());
        }
    }
}
