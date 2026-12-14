import org.l2jmobius.L2ClientDat;
import org.l2jmobius.actions.ActionTask;
import org.l2jmobius.actions.OpenDat;
import org.l2jmobius.clientcryptor.DatFile;
import org.l2jmobius.clientcryptor.crypt.DatCrypter;
import org.l2jmobius.config.ConfigDebug;
import org.l2jmobius.config.ConfigWindow;
import org.l2jmobius.data.GameDataName;
import org.l2jmobius.xml.Descriptor;
import org.l2jmobius.xml.DescriptorWriter;
import org.l2jmobius.xml.ParamNode;
import java.util.List;
import javax.swing.JTextArea;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.Map;

/** Bridge to the bundled engine, including its shared name dictionary. */
final class EngineSupport {
    static final String DICTIONARY = "L2GameDataName.dat";
    static void initialize() throws Exception {
        // The original engine logs to its GUI even during dictionary loading.
        Field log = L2ClientDat.class.getDeclaredField("_textPaneLog");
        log.setAccessible(true);
        JTextArea sink = new JTextArea() {
            @Override public void append(String text) { /* engine also logs to java.util.logging */ }
        };
        log.set(null, sink);
        ConfigWindow.load();
        ConfigDebug.load();
        ConfigDebug.DAT_REPLACEMENT_NAMES = true;
        ConfigDebug.DAT_REPLACEMENT_ENUMS = true;
        ConfigDebug.ENCRYPT = true;
        if (ConfigWindow.CURRENT_FORMATTER == null) ConfigWindow.CURRENT_FORMATTER = "Enabled";
    }
    static int dictionarySize() throws Exception {
        Field names = GameDataName.class.getDeclaredField("_names");
        names.setAccessible(true);
        return ((Map<?,?>) names.get(GameDataName.getInstance())).size();
    }
    // The engine keeps schema traversal package-private; inspect its actual MAP_INT nodes.
    static boolean usesNames(Descriptor descriptor) throws Exception {
        if (descriptor == null) return false;
        var method = Descriptor.class.getDeclaredMethod("getNodes");
        method.setAccessible(true);
        return containsNameNodes((List<?>) method.invoke(descriptor));
    }
    private static boolean containsNameNodes(List<?> nodes) throws Exception {
        var sub = ParamNode.class.getDeclaredMethod("getSubNodes");
        sub.setAccessible(true);
        for (Object value : nodes) {
            ParamNode node = (ParamNode) value;
            if (node.getType() != null && node.getType().name().equals("MAP_INT")) return true;
            List<?> children = (List<?>) sub.invoke(node);
            if (children != null && containsNameNodes(children)) return true;
        }
        return false;
    }
    static String decode(ActionTask task, String chronicle, File f) throws Exception {
        GameDataName.getInstance().clear();
        return OpenDat.start(task, 100.0, chronicle, f, true);
    }
    static String normalize(String text) { return text.replaceAll("\\r\\n|\\r|\\n", "\r\n"); }
    static void save(ActionTask task, String chronicle, File source, File out, DatCrypter decryptor,
                     DatCrypter encryptor, Descriptor descriptor, String text, boolean mapped) throws Exception {
        Path target = out.toPath().toAbsolutePath().normalize();
        Path parent = target.getParent();
        Path sourceDictionary = source.toPath().toAbsolutePath().getParent().resolve(DICTIONARY);
        Path destinationDictionary = parent.resolve(DICTIONARY);
        if (mapped && (!Files.isRegularFile(sourceDictionary) || decryptor == null))
            throw new IllegalStateException("A matching L2GameDataName.dat and source DAT are required to save resolved names. Open the DAT from its original system folder.");
        if (mapped && Files.exists(destinationDictionary) && Files.mismatch(sourceDictionary, destinationDictionary) != -1)
            throw new IllegalStateException("Destination contains a different L2GameDataName.dat. Save to the original system folder or a separate empty folder.");
        if (mapped && target.equals(destinationDictionary)) throw new IllegalStateException("Cannot overwrite the name dictionary with another DAT.");
        Path stage = Files.createTempDirectory(parent, ".l2spreadsheet-");
        Path stagedFile = stage.resolve(target.getFileName());
        Path stagedDictionary = stage.resolve(DICTIONARY);
        try {
            GameDataName.getInstance().clear();
            int originalCount = 0;
            if (mapped) {
                Files.copy(sourceDictionary, stagedDictionary);
                GameDataName.getInstance().getString(stagedFile.toFile(), decryptor, 0, true);
                originalCount = dictionarySize();
                if (originalCount == 0) throw new IllegalStateException("Could not load the matching L2GameDataName.dat; refusing to save.");
            }
            byte[] packed = DescriptorWriter.parseData(task, 100.0, stagedFile.toFile(), encryptor, descriptor, normalize(text), false);
            if (packed == null || packed.length == 0) throw new IllegalStateException("Engine failed to pack the data.");
            if (mapped && dictionarySize() != originalCount) GameDataName.getInstance().checkAndUpdate(stage.toString(), encryptor);
            DatFile.encrypt(packed, stagedFile.toString(), encryptor);
            String verified = decode(task, chronicle, stagedFile.toFile());
            if (verified == null || !normalize(verified).strip().equals(normalize(text).strip()))
                throw new IllegalStateException("Saved DAT did not decode back to the same text. Original files were not changed. Check field values and structure.");
            // Commit the dictionary first: it is append-only, so old DAT references remain valid.
            if (mapped && (!Files.exists(destinationDictionary) || Files.mismatch(stagedDictionary, destinationDictionary) != -1)) {
                if (Files.exists(destinationDictionary)) backup(destinationDictionary);
                replace(stagedDictionary, destinationDictionary);
            }
            if (Files.exists(target)) backup(target);
            replace(stagedFile, target);
        } finally {
            GameDataName.getInstance().clear();
            try (var files = Files.list(stage)) { for (Path file : files.toList()) Files.deleteIfExists(file); }
            Files.deleteIfExists(stage);
        }
    }
    static void replace(Path from, Path to) throws Exception {
        try { Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException e) { Files.move(from, to, StandardCopyOption.REPLACE_EXISTING); }
    }
    static void backup(Path file) throws Exception {
        Path copy = file.resolveSibling(file.getFileName() + ".bak");
        if (!Files.exists(copy)) Files.copy(file, copy);
    }
}
