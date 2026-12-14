public class TestBulkPaste {
 public static void main(String[] args) {
  var m = new RecordTableModel();
  String a="x_begin\tid=1\toptional=yes\tx_end", b="x_begin\tid=2\tx_end";
  m.setText(a+"\n"+b);
  String copied=m.copyRecords(new int[]{0,1});
  int dest=m.addRow(-1);
  if(m.pasteRecords(dest,copied)!=2 || m.getRowCount()!=4 || !m.lineText(2).equals(a) || !m.lineText(3).equals(b)) throw new AssertionError(m.getText());
  if(!m.getText().equals(a+"\n"+b+"\n"+a+"\n"+b)) throw new AssertionError(m.getText());
  String before=m.getText();
  try {m.pasteRecords(dest,"x_begin\tunknown=1\tx_end");throw new AssertionError();} catch(IllegalArgumentException expected){}
  if(!before.equals(m.getText())) throw new AssertionError();
  System.out.println("PASS bulk record paste");
 }
}
