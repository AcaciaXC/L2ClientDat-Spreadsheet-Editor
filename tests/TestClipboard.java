public class TestClipboard {
 public static void main(String[] args) {
  var m=new RecordTableModel();
  String[] keys="id UNK_0 message group color sound voice win font lftime bkg anim scrnmsg scrnparam gfxscrnmsg gfxscrnparam type".split(" ");
  StringBuilder b=new StringBuilder("msg_begin"); for(String k:keys)b.append('\t').append(k).append("=old"); b.append("\tmsg_end");
  m.setText(b.toString()); int r=m.addRow(-1);
  String t="19999\t1\t[$s1]\tnone\tB09B79FF\t[None]\t[None]\t0\t0\t0\t0\t0\t[]\t[]\t[$s1]\t[]\t[none]";
  if(m.pasteCells(r,1,t+"\r\n"+t)!=2 || m.getRowCount()!=3)throw new AssertionError();
  if(!m.copyCells(new int[]{r},new int[]{0}).equals(t))throw new AssertionError();
  if(!m.lineText(r).contains("gfxscrnmsg=[$s1]"))throw new AssertionError();
  m.pasteCells(r,2,"\t"); if(!m.getValueAt(r,3).equals(""))throw new AssertionError();
  String before=m.getText(); try {m.pasteCells(r,17,"a\tb");throw new AssertionError();}catch(IllegalArgumentException expected){} if(!before.equals(m.getText()))throw new AssertionError();
  System.out.println("PASS clipboard operations");
 }
}
