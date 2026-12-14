import javax.swing.*;
import java.io.File;
import java.nio.file.Files;
import java.util.prefs.Preferences;
public class TestChooser {
    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("l2chooser-").toFile();
        var prefs = Preferences.userRoot().node("L2ClientDatSpreadsheetEditor");
        String old = prefs.get("lastDirectory", null);
        try {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    var remember = L2SpreadsheetEditor.class.getDeclaredMethod("remember", File.class); remember.setAccessible(true);
                    var chooser = L2SpreadsheetEditor.class.getDeclaredMethod("chooser"); chooser.setAccessible(true);
                    var a = new L2SpreadsheetEditor();
                    remember.invoke(a, new File(dir, "Weapongrp.dat"));
                    if (!((JFileChooser)chooser.invoke(a)).getCurrentDirectory().equals(dir)) throw new AssertionError("same-session folder");
                    a.dispose();
                    var b = new L2SpreadsheetEditor();
                    if (!((JFileChooser)chooser.invoke(b)).getCurrentDirectory().equals(dir)) throw new AssertionError("folder after restart");
                    b.dispose();
                } catch (Exception e) { throw new RuntimeException(e); }
            });
            System.out.println("CHOOSER PASS");
        } finally {
            if (old == null) prefs.remove("lastDirectory"); else prefs.put("lastDirectory", old);
            prefs.flush(); dir.delete();
        }
        System.exit(0);
    }
}
