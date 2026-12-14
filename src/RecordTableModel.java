import javax.swing.table.AbstractTableModel;
import java.util.*;
import java.util.regex.*;

/** Lossless tab-delimited engine text projection. Unknown tokens stay in the record. */
public class RecordTableModel extends AbstractTableModel {
    private static final Pattern FIELD = Pattern.compile("([A-Za-z_][A-Za-z0-9_]*)=(.*)", Pattern.DOTALL);
    private final List<Record> rows = new ArrayList<>();
    private final List<String> columns = new ArrayList<>();
    private final Map<String,Integer> indexes = new LinkedHashMap<>();
    private boolean raw;
    private static class Record {
        final String[] tokens;
        String ending;
        final Map<Integer,Integer> cells = new HashMap<>();
        Record(String line, String ending) { this.tokens = line.split("\t", -1); this.ending = ending; }
        String text() { return String.join("\t", tokens); }
    }
    private final javax.swing.undo.UndoManager history = new javax.swing.undo.UndoManager();
    { history.setLimit(20); }
    private int nesting;
    private boolean restoring;
    private record State(List<Record> rows) {}
    private State snapshot() {
        List<Record> copy = new ArrayList<>(rows.size());
        for (Record r : rows) {
            Record c = new Record(r.text(), r.ending); c.cells.putAll(r.cells); copy.add(c);
        }
        return new State(copy);
    }
    private void restore(State state) {
        restoring = true;
        try {
            rows.clear();
            for (Record r : state.rows()) {
                Record c = new Record(r.text(), r.ending); c.cells.putAll(r.cells); rows.add(c);
            }
            fireTableDataChanged();
        } finally { restoring = false; }
    }
    private void recordEdit(Runnable undo, Runnable redo) {
        history.addEdit(new javax.swing.undo.AbstractUndoableEdit() {
            public void undo() { super.undo(); undo.run(); }
            public void redo() { super.redo(); redo.run(); }
        });
    }
    public boolean canUndo() { return history.canUndo(); }
    public boolean canRedo() { return history.canRedo(); }
    public void undo() { if (canUndo()) history.undo(); }
    public void redo() { if (canRedo()) history.redo(); }
    private <T> T transaction(java.util.function.Supplier<T> action) {
        if (nesting > 0 || restoring) return action.get();
        State before = snapshot();
        nesting++;
        try {
            T result = action.get();
            State after = snapshot();
            recordEdit(() -> restore(before), () -> restore(after));
            fireTableDataChanged();
            return result;
        } finally { nesting--; }
    }
    public void setText(String text) {
        history.discardAllEdits(); rows.clear(); columns.clear(); indexes.clear(); raw = false;
        Matcher lines = Pattern.compile("([^\\r\\n]*)(\\r\\n|\\r|\\n|$)").matcher(text);
        while (lines.find()) {
            if (lines.start() == lines.end()) continue;
            Record row = new Record(lines.group(1), lines.group(2));
            Map<String,Integer> counts = new HashMap<>();
            for (int i=0; i<row.tokens.length; i++) {
                Matcher field = FIELD.matcher(row.tokens[i]);
                if (!field.matches()) {
                    String token = row.tokens[i].trim();
                    if (!token.isEmpty() && !token.matches("[A-Za-z_][A-Za-z0-9_]*_(begin|end)")) raw = true;
                    continue;
                }
                String name = field.group(1);
                int occurrence = counts.merge(name, 1, Integer::sum);
                String key = occurrence == 1 ? name : name + " [" + occurrence + "]";
                Integer col = indexes.get(key);
                if (col == null) { col = columns.size(); indexes.put(key,col); columns.add(key); }
                row.cells.put(col,i);
            }
            rows.add(row);
        }
        raw = raw || columns.isEmpty();
        fireTableStructureChanged();
    }
    public boolean hasFields(int row) { return row >= 0 && row < rows.size() && !rows.get(row).cells.isEmpty(); }
    public boolean canAddRow() { return rows.stream().anyMatch(r -> !r.cells.isEmpty()); }
    public int addRow(int preferredRow) { return transaction(() -> addRowInternal(preferredRow)); }
    private int addRowInternal(int preferredRow) {
        int template = hasFields(preferredRow) ? preferredRow : -1;
        if (template < 0) {
            for (int i = rows.size() - 1; i >= 0; i--) {
                if (hasFields(i)) { template = i; break; }
            }
        }
        if (template < 0) throw new IllegalArgumentException("No structured record schema available.");
        Record original = rows.get(template);
        String[] tokens = original.tokens.clone();
        for (int i : original.cells.values()) tokens[i] = tokens[i].substring(0, tokens[i].indexOf('=') + 1);
        String newline = original.ending.isEmpty() ? rows.stream().map(r -> r.ending).filter(e -> !e.isEmpty()).findFirst().orElse("\r\n") : original.ending;
        Record blank = new Record(String.join("\t", tokens), newline);
        blank.cells.putAll(original.cells);
        int at = rows.size();
        Record last = rows.get(at - 1);
        if (last.ending.isEmpty()) { last.ending = newline; blank.ending = ""; }
        rows.add(blank);
        fireTableRowsInserted(at, at);
        return at;
    }
    public int duplicateRow(int row, boolean append) { return transaction(() -> duplicateRowInternal(row, append)); }
    private int duplicateRowInternal(int row, boolean append) {
        if (!hasFields(row)) throw new IllegalArgumentException("Select a structured record first.");
        Record original = rows.get(row);
        int at = append ? rows.size() : row + 1;
        String newline = original.ending;
        if (newline.isEmpty()) newline = rows.stream().map(r -> r.ending).filter(e -> !e.isEmpty()).findFirst().orElse("\r\n");
        Record copy = new Record(original.text(), newline);
        copy.cells.putAll(original.cells);
        if (at == rows.size() && !rows.isEmpty()) {
            Record last = rows.get(at - 1);
            if (last.ending.isEmpty()) { last.ending = newline; copy.ending = ""; }
        }
        rows.add(at, copy);
        fireTableRowsInserted(at, at);
        return at;
    }
    public String copyCells(int[] selectedRows, int[] selectedCols) {
        StringJoiner lines = new StringJoiner("\n");
        boolean whole = selectedCols.length == 0 || selectedCols[0] == 0;
        for (int r : selectedRows) {
            StringJoiner values = new StringJoiner("\t");
            for (int c = 1; c <= columns.size(); c++) {
                if (whole || Arrays.binarySearch(selectedCols, c) >= 0) values.add(String.valueOf(getValueAt(r,c)));
            }
            lines.add(values.toString());
        }
        return lines.toString();
    }
    public String copyRecords(int[] selectedRows) {
        StringJoiner out = new StringJoiner("\n");
        for (int r : selectedRows) {
            if (!hasFields(r)) throw new IllegalArgumentException("Select structured records only.");
            out.add(lineText(r));
        }
        return out.toString();
    }
    public int pasteRecords(int row, String text) { return transaction(() -> pasteRecordsInternal(row, text)); }
    private int pasteRecordsInternal(int row, String text) {
        if (!hasFields(row)) throw new IllegalArgumentException("Select a structured destination row.");
        RecordTableModel source = new RecordTableModel();
        source.setText(text);
        if (source.rows.isEmpty()) return 0;
        List<Record> copies = new ArrayList<>();
        String newline = rows.get(row).ending;
        if (newline.isEmpty()) newline = rows.stream().map(r -> r.ending).filter(e -> !e.isEmpty()).findFirst().orElse("\r\n");
        for (Record original : source.rows) {
            if (original.cells.isEmpty()) throw new IllegalArgumentException("Clipboard contains an unstructured record.");
            Record copy = new Record(original.text(), newline);
            for (var entry : original.cells.entrySet()) {
                Integer target = indexes.get(source.columns.get(entry.getKey()));
                if (target == null) throw new IllegalArgumentException("Clipboard record schema differs from destination.");
                copy.cells.put(target, entry.getValue());
            }
            copies.add(copy);
        }
        int oldSize = rows.size();
        boolean noFinalNewline = rows.get(oldSize-1).ending.isEmpty();
        for (int i=0; i<copies.size(); i++) {
            int at = row+i;
            Record copy = copies.get(i);
            if (at < rows.size()) {
                copy.ending = rows.get(at).ending;
                rows.set(at, copy);
            } else {
                if (rows.get(at-1).ending.isEmpty()) rows.get(at-1).ending = newline;
                rows.add(copy);
            }
        }
        if (noFinalNewline) rows.get(rows.size()-1).ending = "";
        fireTableDataChanged();
        return copies.size();
    }
    public int pasteCells(int row, int col, String text) { return transaction(() -> pasteCellsInternal(row, col, text)); }
    private int pasteCellsInternal(int row, int col, String text) {
        if (!hasFields(row) || col < 1) throw new IllegalArgumentException("Select a structured destination row.");
        String[] lines = text.split("\\r\\n|\\n|\\r", -1);
        int count = lines.length;
        if (count > 1 && lines[count-1].isEmpty()) count--;
        List<String[]> values = new ArrayList<>();
        for (int i=0; i<count; i++) {
            String[] cells = lines[i].split("\t", -1);
            int target = Math.min(row+i, rows.size()-1);
            if (row+i >= rows.size()) target = row;
            for (int j=0; j<cells.length; j++) {
                if (col+j > columns.size() || (!isCellEditable(target,col+j) && !cells[j].isEmpty())) throw new IllegalArgumentException("Clipboard does not fit the editable columns at row " + (row+i+1) + ". Nothing pasted.");
            }
            values.add(cells);
        }
        for (int i=0; i<count; i++) {
            if (row+i >= rows.size()) addRow(row);
            String[] cells = values.get(i);
            for (int j=0; j<cells.length; j++) setValueAt(cells[j],row+i,col+j);
        }
        return count;
    }
    public void deleteRow(int row) { transaction(() -> { deleteRowInternal(row); return null; }); }
    private void deleteRowInternal(int row) {
        rows.remove(row);
        fireTableRowsDeleted(row, row);
    }
    public String getText() { StringBuilder b = new StringBuilder(); for (Record r:rows) b.append(r.text()).append(r.ending); return b.toString(); }
    public String lineText(int r) { return rows.get(r).text(); }
    public int getRowCount() { return rows.size(); }
    public int getColumnCount() { return 1 + columns.size() + (raw ? 1 : 0); }
    public String getColumnName(int c) { return c == 0 ? "Line" : c <= columns.size() ? columns.get(c-1) : "Raw record"; }
    public Object getValueAt(int r,int c) {
        if(c==0) return r+1;
        Record row=rows.get(r);
        if(c>columns.size()) return row.text();
        Integer i=row.cells.get(c-1);
        return i==null ? "" : row.tokens[i].substring(row.tokens[i].indexOf('=')+1);
    }
    public boolean isCellEditable(int r,int c) { return c>0 && c<=columns.size() && rows.get(r).cells.containsKey(c-1); }
    public void setValueAt(Object value,int r,int c) {
        if(!isCellEditable(r,c)) return;
        String v=String.valueOf(value);
        if(v.indexOf('\t')>=0 || v.indexOf('\r')>=0 || v.indexOf('\n')>=0) return;
        Record row=rows.get(r); int i=row.cells.get(c-1);
        String old = row.tokens[i];
        String next = old.substring(0,old.indexOf('=')+1)+v;
        if (old.equals(next)) return;
        row.tokens[i]=next;
        if (nesting == 0 && !restoring) recordEdit(
            () -> { rows.get(r).tokens[i] = old; fireTableRowsUpdated(r,r); },
            () -> { rows.get(r).tokens[i] = next; fireTableRowsUpdated(r,r); });
        fireTableRowsUpdated(r,r);
    }
}
