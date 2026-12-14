import org.l2jmobius.actions.ActionTask;
import org.l2jmobius.actions.OpenDat;
import org.l2jmobius.clientcryptor.crypt.DatCrypter;
import org.l2jmobius.xml.CryptVersionParser;
import org.l2jmobius.xml.Descriptor;
import org.l2jmobius.xml.DescriptorParser;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.prefs.Preferences;
import org.l2jmobius.config.ConfigWindow;

public class L2SpreadsheetEditor extends JFrame {
    private final JTextField filter = new JTextField();
    private final JLabel status = new JLabel("Open a DAT or exported TXT file to begin.");
    private final RecordTableModel model = new RecordTableModel();
    private final JTable table = new JTable(model) {
        @Override public void changeSelection(int row, int col, boolean toggle, boolean extend) {
            if (col != 0) { super.changeSelection(row, col, toggle, extend); return; }
            ListSelectionModel selection = getSelectionModel();
            int anchor = selection.getAnchorSelectionIndex();
            if (extend && anchor >= 0 && anchor < getRowCount()) {
                if (toggle) selection.addSelectionInterval(anchor, row);
                else selection.setSelectionInterval(anchor, row);
                selection.setAnchorSelectionIndex(anchor);
            } else if (toggle) {
                if (selection.isSelectedIndex(row)) selection.removeSelectionInterval(row, row);
                else selection.addSelectionInterval(row, row);
            } else selection.setSelectionInterval(row, row);
            setColumnSelectionInterval(0, getColumnCount() - 1);
            scrollRectToVisible(getCellRect(row, 0, true));
        }
    };
    private final JTextArea ini = new JTextArea();
    private final javax.swing.undo.UndoManager iniHistory = new javax.swing.undo.UndoManager();
    private final JScrollPane editorScroll = new JScrollPane(table);
    private boolean iniMode;
    private boolean loadingIni;
    private JButton[] spreadsheetControls;
    private java.nio.charset.Charset iniCharset = StandardCharsets.UTF_8;
    private byte[] iniBom = new byte[0];
    private DatCrypter iniEncryptor;
    private final JTextArea numbers = new JTextArea("1");
    private void updateNumbers() {
        StringBuilder b = new StringBuilder();
        for (int i=1; i<=ini.getLineCount(); i++) b.append(i).append('\n');
        numbers.setText(b.toString());
    }
    private void switchMode(boolean text) {
        searchQuery = null;
        iniMode = text;
        editorScroll.setViewportView(text ? ini : table);
        editorScroll.setRowHeaderView(text ? numbers : null);
        for (JButton button : spreadsheetControls) button.setEnabled(!text);
        refreshHistory();
    }
    private String documentText() { return iniMode ? ini.getText() : model.getText(); }
    private String readIni(File f) throws Exception {
        byte[] bytes = Files.readAllBytes(f.toPath());
        DatCrypter encryptor = null;
        if (bytes.length >= 28 && new String(bytes, 0, 28, StandardCharsets.UTF_16LE).matches("Lineage2Ver[0-9]{3}")) {
            java.nio.ByteBuffer decrypted = OpenDat.decrypt(f, true);
            if (decrypted == null) throw new java.io.IOException("Unable to decrypt INI file.");
            DatCrypter decoder = OpenDat.getLastDatCrypter(f);
            encryptor = CryptVersionParser.getInstance().getEncryptKey(decoder.getName());
            if (encryptor == null) throw new java.io.IOException("No matching INI encryption key: " + decoder.getName());
            bytes = new byte[decrypted.remaining()]; decrypted.get(bytes);
        }
        int offset = 0;
        java.nio.charset.Charset charset = StandardCharsets.UTF_8;
        if (bytes.length >= 3 && (bytes[0]&255)==239 && (bytes[1]&255)==187 && (bytes[2]&255)==191) offset=3;
        else if (bytes.length>=2 && (bytes[0]&255)==255 && (bytes[1]&255)==254) { offset=2; charset=StandardCharsets.UTF_16LE; }
        else if (bytes.length>=2 && (bytes[0]&255)==254 && (bytes[1]&255)==255) { offset=2; charset=StandardCharsets.UTF_16BE; }
        String decoded;
        try { decoded = charset.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes, offset, bytes.length-offset)).toString(); }
        catch (java.nio.charset.CharacterCodingException ex) {
            if (offset != 0) throw ex;
            charset = java.nio.charset.Charset.forName("windows-1252");
            decoded = charset.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        }
        iniEncryptor = encryptor;
        iniCharset=charset; iniBom=java.util.Arrays.copyOf(bytes, offset);
        return decoded;
    }
    private final JButton undoButton = new JButton("Undo");
    private final JButton redoButton = new JButton("Redo");
    private void refreshHistory() {
        undoButton.setEnabled(iniMode ? iniHistory.canUndo() : model.canUndo()); redoButton.setEnabled(iniMode ? iniHistory.canRedo() : model.canRedo());
    }
    private void historyAction(boolean undo) {
        if (iniMode) { if (undo && iniHistory.canUndo()) iniHistory.undo(); else if (!undo && iniHistory.canRedo()) iniHistory.redo(); refreshHistory(); return; }
        if (table.isEditing() && !table.getCellEditor().stopCellEditing()) return;
        if (undo ? model.canUndo() : model.canRedo()) {
            if (undo) model.undo(); else model.redo();
            status.setText(undo ? "Change undone." : "Change redone.");
        }
        refreshHistory();
    }
    private void installHistory() {
        undoButton.addActionListener(e -> historyAction(true));
        redoButton.addActionListener(e -> historyAction(false));
        undoButton.setToolTipText("Ctrl+Z"); redoButton.setToolTipText("Ctrl+Y / Ctrl+Shift+Z");
        model.addTableModelListener(e -> refreshHistory());
        refreshHistory();
        int ctrl = java.awt.event.InputEvent.CTRL_DOWN_MASK;
        for (JComponent target : new JComponent[]{getRootPane(), table, ini}) {
            InputMap map = target.getInputMap(target == ini ? JComponent.WHEN_FOCUSED : target == table ? JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT : JComponent.WHEN_IN_FOCUSED_WINDOW);
            map.put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_Z, ctrl), "historyUndo");
            map.put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_Y, ctrl), "historyRedo");
            map.put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_Z, ctrl | java.awt.event.InputEvent.SHIFT_DOWN_MASK), "historyRedo");
            target.getActionMap().put("historyUndo", new AbstractAction() { public void actionPerformed(java.awt.event.ActionEvent e) { historyAction(true); }});
            target.getActionMap().put("historyRedo", new AbstractAction() { public void actionPerformed(java.awt.event.ActionEvent e) { historyAction(false); }});
        }
    }
    private File currentFile;
    private File sourceDat;
    private DatCrypter sourceDecryptor;
    private String openedChronicle;
    private final Preferences preferences = Preferences.userRoot().node("L2ClientDatSpreadsheetEditor");
    private File lastDirectory = new File(preferences.get("lastDirectory", System.getProperty("user.home")));
    private JFileChooser chooser() {
        JFileChooser chooser = new JFileChooser(lastDirectory.isDirectory() ? lastDirectory : new File(System.getProperty("user.home")));
        chooser.setFileHidingEnabled(false);
        return chooser;
    }
    private void remember(File file) {
        lastDirectory = file.getAbsoluteFile().getParentFile();
        preferences.put("lastDirectory", lastDirectory.getPath());
        try { preferences.flush(); } catch (java.util.prefs.BackingStoreException ex) { /* folder remains remembered for this session */ }
    }
    private String chronicle = "Orc Village - Warg";
    private DatCrypter currentCrypter;
    private Descriptor currentDescriptor;
    private String sourceText = "";


    public L2SpreadsheetEditor() {
        super("L2ClientDat Spreadsheet Editor");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) {
                if (confirmLeave()) System.exit(0);
            }
        });
        setMinimumSize(new Dimension(950, 650));
        setSize(1400, 800);
        setLocationRelativeTo(null);
        try {
            EngineSupport.initialize();
            DescriptorParser.getInstance().parse();
            CryptVersionParser.getInstance().parse();
            currentCrypter = CryptVersionParser.getInstance().getEncryptKey("v413_encdec");
            if (DescriptorParser.getInstance().getChronicleNames().contains(ConfigWindow.CURRENT_CHRONICLE)) chronicle = ConfigWindow.CURRENT_CHRONICLE;
        } catch (Exception ex) {
            showError("Could not initialize L2ClientDat engine/configuration", ex);
        }

        JButton open = new JButton("Open DAT / TXT / INI"); open.addActionListener(e -> openFile());
        JButton save = new JButton("Save"); save.addActionListener(e -> saveCurrent());
        JButton saveAs = new JButton("Save As…"); saveAs.addActionListener(e -> saveAs());
        JButton export = new JButton("Export TXT"); export.addActionListener(e -> exportTxt());
        JButton addRow = new JButton("Add Row"); addRow.addActionListener(e -> copyRow(true));
        JButton duplicate = new JButton("Duplicate Row"); duplicate.addActionListener(e -> copyRow(false));
        JButton delete = new JButton("Delete Row"); delete.addActionListener(e -> deleteRow());
        JButton previous = new JButton("Find Previous"); previous.addActionListener(e -> findMatch(false));
        JButton next = new JButton("Find Next"); next.addActionListener(e -> findMatch(true));
        filter.addActionListener(e -> findMatch(true));
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
            KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_F, java.awt.event.InputEvent.CTRL_DOWN_MASK), "focusFind");
        getRootPane().getActionMap().put("focusFind", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) {
                filter.requestFocusInWindow();
                filter.selectAll();
            }
        });
        filter.getInputMap().put(KeyStroke.getKeyStroke("shift ENTER"), "findPrevious");
        filter.getActionMap().put("findPrevious", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { findMatch(false); }
        });
        String[] availableStructures = DescriptorParser.getInstance().getChronicleNames().toArray(String[]::new);
        JComboBox<String> chronicleBox = new JComboBox<>(availableStructures);
        chronicleBox.setSelectedItem(chronicle);
        chronicleBox.addActionListener(e -> { chronicle = (String) chronicleBox.getSelectedItem(); ConfigWindow.save("CURRENT_CHRONICLE", chronicle); status.setText("Structure: " + chronicle + " (used for next open)"); });

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 7));
        toolbar.add(open); toolbar.add(save); toolbar.add(saveAs); toolbar.add(export);
        toolbar.add(undoButton); toolbar.add(redoButton);
        toolbar.add(addRow); toolbar.add(duplicate); toolbar.add(delete);
        toolbar.add(new JLabel("Structure:")); toolbar.add(chronicleBox);
        JPanel search = new JPanel(new BorderLayout(6, 0));
        search.setBorder(BorderFactory.createEmptyBorder(0, 8, 7, 8));
        search.add(new JLabel("Find text:"), BorderLayout.WEST); search.add(filter, BorderLayout.CENTER); JPanel searchButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        searchButtons.add(previous); searchButtons.add(next); search.add(searchButtons, BorderLayout.EAST);

        table.setFillsViewportHeight(true);
        table.setRowHeight(25);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setCellSelectionEnabled(true);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        installClipboard();
        installHistory();
        table.setDefaultRenderer(Object.class, new javax.swing.table.DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus, int row, int col) {
                super.getTableCellRendererComponent(t, value, selected, focus, row, col);
                setToolTipText(value == null ? null : value.toString()); return this;
            }
        });
        configureColumns();
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);

        JPanel north = new JPanel(new BorderLayout());
        north.add(toolbar, BorderLayout.NORTH);
        north.add(search, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);
        spreadsheetControls = new JButton[]{addRow, duplicate, delete, export};
        ini.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        numbers.setFont(ini.getFont()); numbers.setEditable(false); numbers.setFocusable(false);
        numbers.setBackground(UIManager.getColor("Panel.background"));
        ini.getDocument().addUndoableEditListener(e -> { if (!loadingIni) iniHistory.addEdit(e.getEdit()); refreshHistory(); });
        ini.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { updateNumbers(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { updateNumbers(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { updateNumbers(); }
        });
        add(editorScroll, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout()); bottom.setBorder(BorderFactory.createEmptyBorder(6, 9, 6, 9)); bottom.add(status, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
    }

    private static final java.awt.datatransfer.DataFlavor RECORD_FLAVOR = new java.awt.datatransfer.DataFlavor("application/x-l2clientdat-records;class=java.lang.String", "L2ClientDat records");
    private void installClipboard() {
        int shortcut = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_C, shortcut), "copyCells");
        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_V, shortcut), "pasteCells");
        table.getActionMap().put("copyCells", new AbstractAction() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                try {
                    int[] rows = table.getSelectedRows(), cols = table.getSelectedColumns();
                    if (rows.length == 0) return;
                    String text = model.copyCells(rows, cols);
                    java.awt.datatransfer.Transferable payload = new java.awt.datatransfer.StringSelection(text);
                    if (cols.length == 0 || cols[0] == 0) {
                        String records = model.copyRecords(rows);
                        payload = new java.awt.datatransfer.Transferable() {
                            public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() { return new java.awt.datatransfer.DataFlavor[]{RECORD_FLAVOR, java.awt.datatransfer.DataFlavor.stringFlavor}; }
                            public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor f) { return f.equals(RECORD_FLAVOR) || f.equals(java.awt.datatransfer.DataFlavor.stringFlavor); }
                            public Object getTransferData(java.awt.datatransfer.DataFlavor f) throws java.awt.datatransfer.UnsupportedFlavorException {
                                if (f.equals(RECORD_FLAVOR)) return records;
                                if (f.equals(java.awt.datatransfer.DataFlavor.stringFlavor)) return text;
                                throw new java.awt.datatransfer.UnsupportedFlavorException(f);
                            }
                        };
                    }
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(payload, null);
                    status.setText("Copied " + rows.length + " row(s) to clipboard.");
                } catch (Exception ex) { showError("Copy failed", ex); }
            }
        });
        table.getActionMap().put("pasteCells", new AbstractAction() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                try {
                    if (table.isEditing() && !table.getCellEditor().stopCellEditing()) return;
                    int row = table.getSelectedRow(), col = table.getSelectedColumn();
                    if (row < 0) throw new IllegalArgumentException("Select a destination row first.");
                    var clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
                    int count;
                    if (clipboard.isDataFlavorAvailable(RECORD_FLAVOR)) {
                        count = model.pasteRecords(row, (String) clipboard.getData(RECORD_FLAVOR));
                    } else {
                        String text = (String) clipboard.getData(java.awt.datatransfer.DataFlavor.stringFlavor);
                        count = model.pasteCells(row, Math.max(1, col), text);
                    }
                    table.setRowSelectionInterval(row, row + count - 1);
                    status.setText("Pasted " + count + " row(s).");
                } catch (Exception ex) { showError("Paste failed", ex); }
            }
        });

    }

    private boolean confirmLeave() {
        if (table.isEditing() && !table.getCellEditor().stopCellEditing()) return false;
        if (currentFile == null || documentText().equals(sourceText)) return true;
        Object[] options = {"Save", "Don't Save", "Cancel"};
        int choice = JOptionPane.showOptionDialog(this,
            "You have unsaved changes. Save before continuing?",
            "Unsaved Changes", JOptionPane.YES_NO_CANCEL_OPTION,
            JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0) return saveTo(currentFile);
        return choice == 1;
    }

    private void openFile() {
        JFileChooser chooser = chooser();
        chooser.setFileFilter(new FileNameExtensionFilter("L2 DAT / TXT (*.dat, *.txt, *.ini)", "dat", "txt", "ini"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = chooser.getSelectedFile().getAbsoluteFile();
        remember(f);
        try {
            if (!confirmLeave()) return;
            if (f.getName().toLowerCase().endsWith(".ini")) {
                String raw = readIni(f);
                loadingIni=true; try { ini.setText(raw); } finally { loadingIni=false; }
                iniHistory.discardAllEdits(); ini.setCaretPosition(0);
                currentFile=f; sourceText=ini.getText(); switchMode(true);
                status.setText(f.getName()+" | INI text editor | "+(iniEncryptor==null?iniCharset.name():iniEncryptor.getName())); return;
            }
            String decoded;
            DatCrypter encryptor = null, decryptor = null;
            Descriptor descriptor = null;
            boolean mapped = false;
            boolean txt = f.getName().toLowerCase().endsWith(".txt");
            if (txt) {
                decoded = Files.readString(f.toPath(), StandardCharsets.UTF_8);
            } else {
                status.setText("Decoding with the bundled L2ClientDat engine…");
                decoded = EngineSupport.decode(new QuietTask(), chronicle, f);
                if (decoded == null || decoded.isEmpty()) {
                    status.setText("DAT decoding failed; previous document retained.");
                    JOptionPane.showMessageDialog(this,
                        "Unable to decode " + f.getName() + " using the selected version (" + chronicle + ").\n"
                        + "Please check the structure version, encryption key and file compatibility, then try again.",
                        "Incompatible DAT Version", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                decryptor = OpenDat.getLastDatCrypter(f);
                encryptor = decryptor == null ? null : CryptVersionParser.getInstance().getEncryptKey(decryptor.getName());
                descriptor = DescriptorParser.getInstance().findDescriptorForFile(chronicle, f.getName());
                mapped = EngineSupport.usesNames(descriptor);
            }
            currentFile = f; sourceDat = txt ? null : f; sourceDecryptor = decryptor;
            currentCrypter = encryptor; currentDescriptor = descriptor; openedChronicle = chronicle;
            sourceText = decoded; model.setText(decoded); configureColumns(); switchMode(false);
            status.setText(f.getName() + "  |  " + model.getRowCount() + " editable lines  |  " + (encryptor == null ? "TXT / raw" : encryptor.getName()) + (decoded.contains("<StrID:") ? "  |  Unresolved name IDs" : mapped && EngineSupport.dictionarySize() > 0 ? "  |  Names resolved" : ""));
            if (decoded.contains("<StrID:")) JOptionPane.showMessageDialog(this, "Some name references could not be resolved. Keep the matching L2GameDataName.dat beside this DAT in the original system folder. Unresolved IDs are shown as <StrID:n> rather than guessed.", "Unresolved names", JOptionPane.WARNING_MESSAGE);
        } catch (Exception ex) { showError("Open failed", ex); status.setText("Open failed; previous document retained."); }
    }

    private void saveCurrent() {
        if (currentFile == null) { saveAs(); return; }
        saveTo(currentFile);
    }
    private void saveAs() {
        if (currentFile == null) { JOptionPane.showMessageDialog(this, "Open a file first."); return; }
        JFileChooser chooser = chooser();
        chooser.setSelectedFile(currentFile.getAbsoluteFile());
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File out = chooser.getSelectedFile().getAbsoluteFile();
            if (!out.getName().contains(".")) out = new File(out.getParentFile(), out.getName() + (iniMode ? ".ini" : ".dat"));
            if (out.exists() && !out.equals(currentFile) && JOptionPane.showConfirmDialog(this, "Replace " + out.getName() + "?", "Save As", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            saveTo(out);
        }
    }
    private void exportTxt() {
        if (currentFile == null) { JOptionPane.showMessageDialog(this, "Open a file first."); return; }
        JFileChooser chooser = chooser();
        chooser.setSelectedFile(new File(currentFile.getAbsoluteFile().getParentFile(), currentFile.getName().replaceFirst("\\.[^.]+$", "") + ".txt"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try { if (table.isEditing() && !table.getCellEditor().stopCellEditing()) return; Files.writeString(chooser.getSelectedFile().toPath(), model.getText(), StandardCharsets.UTF_8); status.setText("Exported UTF-8 TXT: " + chooser.getSelectedFile().getName()); }
            catch (Exception ex) { showError("TXT export failed", ex); }
        }
    }
    private boolean saveTo(File out) {
        try {
            if (table.isEditing() && !table.getCellEditor().stopCellEditing()) return false;
            String text = documentText();
            if (iniMode) {
                if (!out.getName().toLowerCase().endsWith(".ini")) throw new IllegalArgumentException("Choose an .ini filename.");
                java.nio.ByteBuffer encoded = iniCharset.newEncoder().encode(java.nio.CharBuffer.wrap(text));
                byte[] bytes = new byte[iniBom.length+encoded.remaining()];
                System.arraycopy(iniBom,0,bytes,0,iniBom.length); encoded.get(bytes,iniBom.length,encoded.remaining());
                java.nio.file.Path temp = Files.createTempFile(out.getAbsoluteFile().getParentFile().toPath(), "ini-save-", ".tmp");
                try {
                    if (iniEncryptor == null) Files.write(temp, bytes);
                    else if (iniEncryptor.getCode() == 111) {
                        byte[] encrypted = new byte[28 + bytes.length];
                        System.arraycopy("Lineage2Ver111".getBytes(StandardCharsets.UTF_16LE), 0, encrypted, 0, 28);
                        for (int i=0;i<bytes.length;i++) encrypted[28+i]=(byte)(bytes[i]^172);
                        Files.write(temp, encrypted);
                    } else org.l2jmobius.clientcryptor.DatFile.encrypt(bytes, temp.toString(), iniEncryptor);
                    Files.move(temp, out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } finally { Files.deleteIfExists(temp); }
                currentFile=out; sourceText=text; status.setText("Saved: "+out); return true;
            }
            if (out.getName().toLowerCase().endsWith(".txt")) {
                Files.writeString(out.toPath(), text, StandardCharsets.UTF_8);
            } else {
                Descriptor descriptor = DescriptorParser.getInstance().findDescriptorForFile(openedChronicle, out.getName());
                if (descriptor == null || (currentDescriptor != null && currentDescriptor != descriptor)) throw new IllegalStateException("Output filename must match the DAT schema (" + openedChronicle + ").");
                if (text.contains("<StrID:")) throw new IllegalStateException("Resolve all missing name IDs using the matching L2GameDataName.dat before saving DAT.");
                File source = sourceDat == null ? currentFile : sourceDat;
                DatCrypter enc = currentCrypter, dec = sourceDecryptor;
                if (sourceDat == null) {
                    // Preserve TXT -> DAT using the existing default v413_encdec profile.
                    enc = CryptVersionParser.getInstance().getEncryptKey("v413_encdec");
                    dec = CryptVersionParser.getInstance().getDecryptKey("v413_encdec");
                }
                if (enc == null) throw new IllegalStateException("The original DAT encryption profile has no matching encryptor in the bundled engine. Export TXT instead.");
                boolean mapped = EngineSupport.usesNames(descriptor);
                EngineSupport.save(new QuietTask(), openedChronicle, source, out, dec, enc, descriptor, text, mapped);
                sourceDat = out.getAbsoluteFile(); currentDescriptor = descriptor;
                sourceDecryptor = dec; currentCrypter = enc;
            }
            currentFile = out; sourceText = text;
            status.setText("Saved: " + out.getAbsolutePath());
            return true;
        } catch (Exception ex) { showError("Save failed", ex); return false; }
    }
    private void copyRow(boolean append) {
        if (table.isEditing() && !table.getCellEditor().stopCellEditing()) return;
        int row = table.getSelectedRow();
        if (append ? !model.canAddRow() : !model.hasFields(row)) {
            JOptionPane.showMessageDialog(this, append ? "Open a file containing structured records first." : "Select a structured record to duplicate."); return;
        }
        int at = append ? model.addRow(row) : model.duplicateRow(row, false);
        int col = 1;
        for (int i = 1; i < model.getColumnCount(); i++) {
            if (model.getColumnName(i).equalsIgnoreCase("id")) { col = i; break; }
        }
        table.changeSelection(at, col, false, false);
        table.scrollRectToVisible(table.getCellRect(at, col, true));
        status.setText(append ? "Empty row added. Fill in all required fields before saving." : "Row duplicated. Change its ID and other values before saving.");
        table.requestFocusInWindow();
    }
    private void deleteRow() {
        if (table.isEditing() && !table.getCellEditor().stopCellEditing()) return;
        int row = table.getSelectedRow();
        if (row < 0) return;
        if (JOptionPane.showConfirmDialog(this, "Delete selected line " + (row + 1) + "?", "Delete Row", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        model.deleteRow(row);
        status.setText("Row deleted. Save to apply changes.");
    }

    private String searchQuery, searchValue;
    private int searchRow = -1, searchCol = -1, searchOffset;
    private void findMatch(boolean forward) {
        String q = filter.getText();
        if (q.isBlank()) return;
        if (iniMode) {
            String text = ini.getText();
            int last = text.length() - q.length();
            int start = forward ? ini.getSelectionEnd() : ini.getSelectionStart() - 1;
            int at = -1;
            if (last >= 0) {
                int count = last + 1;
                int pos = forward ? (start > last ? 0 : start) : Math.min(start, last);
                for (int i = 0; i < count; i++) {
                    int candidate = Math.floorMod(pos + (forward ? i : -i), count);
                    if (text.regionMatches(true, candidate, q, 0, q.length())) { at = candidate; break; }
                }
            }
            if (at >= 0) {
                ini.requestFocusInWindow(); ini.select(at, at + q.length());
                status.setText("Match found at character " + (at + 1));
                return;
            }
        } else {
            if (table.isEditing() && !table.getCellEditor().stopCellEditing()) return;
            int rows = table.getRowCount(), cols = table.getColumnCount() - 1;
            if (rows > 0 && cols > 0) {
                long total = (long) rows * cols;
                int row = table.getSelectedRow(), col = table.getSelectedColumn();
                boolean selected = row >= 0 && col > 0;
                long origin = selected ? (long) row * cols + col - 1 : (forward ? 0 : total - 1);
                boolean resume = selected && q.equals(searchQuery) && row == searchRow && col == searchCol
                    && java.util.Objects.equals(searchValue, String.valueOf(table.getValueAt(row, col)));
                for (long step = 0; step <= total; step++) {
                    long index = Math.floorMod(origin + (forward ? step : -step), total);
                    int r = (int)(index / cols), c = (int)(index % cols) + 1;
                    if (!table.isCellEditable(r, c)) continue;
                    String value = String.valueOf(table.getValueAt(r, c));
                    int last = value.length() - q.length();
                    int start = forward ? 0 : last;
                    if (step == 0 && resume) start = forward ? searchOffset + q.length() : searchOffset - 1;
                    for (int at = start; at >= 0 && at <= last; at += forward ? 1 : -1) {
                        if (!value.regionMatches(true, at, q, 0, q.length())) continue;
                        searchQuery = q; searchRow = r; searchCol = c; searchOffset = at; searchValue = value;
                        table.changeSelection(r, c, false, false);
                        table.scrollRectToVisible(table.getCellRect(r, c, true));
                        if (table.editCellAt(r, c) && table.getEditorComponent() instanceof JTextField field) {
                            field.requestFocusInWindow();
                            field.select(at, at + q.length());
                        }
                        status.setText("Match at line " + (r + 1) + " | " + table.getColumnName(c) + " | character " + (at + 1));
                        return;
                    }
                }
            }
        }
        status.setText("No matching text found.");
        Toolkit.getDefaultToolkit().beep();
    }
    private void showError(String title, Exception ex) {
        ex.printStackTrace(); JOptionPane.showMessageDialog(this, title + ":\n" + ex.getMessage(), title, JOptionPane.ERROR_MESSAGE);
    }

    private static class QuietTask extends ActionTask {
        QuietTask() { super(null); }
        @Override protected void action() { }
        @Override public void changeProgress(double progress) { /* headless task: do not notify the original JFrame */ }
    }
    private void configureColumns() {
        for (int i=0; i<table.getColumnCount(); i++) {
            var column = table.getColumnModel().getColumn(i);
            String name = model.getColumnName(i);
            int width = Math.max(100, name.length()*8+24);
            if (name.toLowerCase().contains("description") || name.equals("Raw record")) width = 460;
            else if (name.toLowerCase().matches(".*(texture|mesh|icon|sound|effect).*")) width = Math.max(width, 250);
            else if (name.toLowerCase().contains("name")) width = Math.max(width, 150);
            column.setPreferredWidth(i==0 ? 65 : width);
            if(i==0) column.setMaxWidth(85);
        }
    }
    public static void main(String[] args) { SwingUtilities.invokeLater(() -> new L2SpreadsheetEditor().setVisible(true)); }
}
