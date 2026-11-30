package rollnote;

import rollnote.ui.MainWindow;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.nio.file.Path;

public final class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ex) {
                System.err.println("[RollNote] Could not set the cross-platform look and feel: " + ex);
            }
            MainWindow w = new MainWindow();
            if (Boolean.getBoolean("rollnote.test")) w.setLocation(0, 0);
            if (args.length > 0) {
                try {
                    // loadInitial reports read/parse failures in a dialog
                    w.loadInitial(Path.of(args[0]));
                } catch (Exception ex) {
                    System.err.println("[RollNote] Invalid file argument: " + ex);
                }
            }
            w.setVisible(true);
        });
    }
}
