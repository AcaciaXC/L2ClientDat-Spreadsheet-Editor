public class TestRows {
 public static void main(String[] args) {
  var m = new RecordTableModel();
  String a = "x_begin\tid=1\tmsg=[abc]\tx_end";
  m.setText(a); int r=m.duplicateRow(0,true);
  m.setValueAt("2",r,1); m.setValueAt("[$s1]",r,2);
  if(!m.getText().equals(a+"\r\nx_begin\tid=2\tmsg=[$s1]\tx_end")) throw new AssertionError(m.getText());
  m.duplicateRow(0,false); m.deleteRow(1);
  if(m.getRowCount()!=2) throw new AssertionError();
  m.setText(a+"\n"); m.duplicateRow(0,true);
  if(!m.getText().equals(a+"\n"+a+"\n")) throw new AssertionError();
  m.setText(a); r=m.addRow(-1);
  if(!m.getValueAt(r,1).equals("") || !m.getValueAt(r,2).equals("") || !m.isCellEditable(r,2)) throw new AssertionError("blank cells");
  if(!m.getText().equals(a+"\r\nx_begin\tid=\tmsg=\tx_end")) throw new AssertionError(m.getText());
  m.setValueAt("2",r,1); m.setValueAt("[$s1]",r,2);
  if(!m.getText().endsWith("x_begin\tid=2\tmsg=[$s1]\tx_end")) throw new AssertionError();
  m.duplicateRow(0,false);
  if(!m.lineText(1).equals(a)) throw new AssertionError("duplicate");
  System.out.println("PASS row operations");
 }
}
