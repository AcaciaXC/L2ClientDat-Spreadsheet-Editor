import org.l2jmobius.actions.ActionTask;
import org.l2jmobius.clientcryptor.DatFile;
import org.l2jmobius.data.GameDataName;
import org.l2jmobius.xml.*;
import java.nio.file.*;
import java.io.File;
public class TestEngine {
    static ActionTask task() { return new ActionTask(null) { protected void action() {} public void changeProgress(double p) {} }; }
    static void check(boolean b, String message) { if (!b) throw new AssertionError(message); }
    static final String CHRONICLE = "Homunculus Ch. 2 - Essence Dwelling of Spirits";
    static final String TEXT = "item_begin\ttag=0\tobject_id=80880\tdrop_type=1\tdrop_anim_type=1\tdrop_radius=7\tdrop_height=10\tdrop_texture={{[LineageWeapons_Dragon.aka-zari_suitze_m00];{[LineageMonstersTex4.avarta_z.zariche_suitze_t00]}}}\ticon={[icon.zariche_crossbow_2];[None];[None];[None];[None]}\tdurability=-1\tweight=1580\tmaterial_type=steel\tcrystallizable=0\trelated_quest_id={}\tcolor=3\tis_attribution=1\tproperty_params=0\ticon_panel=[icon.panel_2]\tcomplete_item_dropsound_type=[dropsound_complete_weapon]\tinventory_type=equipment\tbody_part=lrhand\thandness=11\twp_mesh={{[LineageWeapons_Dragon.aka-zari_suitze_m00]};{1}}\ttexture={[LineageMonstersTex4.avarta_z.zariche_suitze_t00]}\titem_sound={[ItemSound.bowgun_big_1];[ItemSound.bowgun_big_2];[ItemSound.bowgun_small_2];[ItemSound.bowgun_small_3]}\tdrop_sound=[ItemSound.itemdrop_arrow]\tequip_sound=[ItemSound.itemequip_blunt]\teffect=[None]\trandom_damage=5\tweapon_type=twohandcrossbow\tcrystal_type=r\tmp_consume=0\tsoulshot_count=1\tspiritshot_count=1\tcurvature=1000\tUNK_10=0\tcan_equip_hero=-1\tis_magic_weapon=0\tertheia_fist_scale=1.0\tjunk=-1\tEnchanted={{[LineageWeapons.rangesample];{1.0;1.0;1.0};{0.0;10.0;0.0};{0.0;0.0;0.0};0.0;0.0;0.0;{0.0;0.0;0.0};{0.0;0.0;0.0};{0.0;0.0;0.0}}}\tvariation_effect_type={9;0;0;0;0;0}\tvariation_icon={[None]}\tensoul_slot_count={0;1}\titem_end";
    public static void main(String[] args) throws Exception {
        EngineSupport.initialize(); DescriptorParser.getInstance().parse(); CryptVersionParser.getInstance().parse();
        var enc = CryptVersionParser.getInstance().getEncryptKey("v413_encdec"); var dec = CryptVersionParser.getInstance().getDecryptKey("v413_encdec");
        var desc = DescriptorParser.getInstance().findDescriptorForFile(CHRONICLE, "Weapongrp.dat");
        check(desc != null && EngineSupport.usesNames(desc),"schema uses mapped names"); Path dir = Files.createTempDirectory("l2fixture-");
        try {
            File f = dir.resolve("Weapongrp.dat").toFile();
            // Seed synthetic name dictionary using the same writer as the reference editor.
            Files.writeString(dir.resolve("L2GameDataName.txt"), "name_begin\tname=[None]\tname_end\n");
            GameDataName.getInstance().clear();
            byte[] raw = DescriptorWriter.parseData(task(), 100, f, enc, desc, TEXT, false);
            check(raw != null && raw.length > 0,"fixture pack");
            GameDataName.getInstance().checkAndUpdate(dir.toString(), enc); DatFile.encrypt(raw, f.getPath(), enc);
            String decoded = EngineSupport.decode(task(), CHRONICLE, f);
            check(TEXT.equals(decoded),"fixture decode:\n"+decoded);
            var model = new RecordTableModel(); model.setText(decoded);
            int icon = -1; for(int c=0;c<model.getColumnCount();c++) if(model.getColumnName(c).equals("icon")) icon=c;
            check(icon>0 && model.getValueAt(0,icon).toString().contains("icon.zariche_crossbow_2"),"icon cell");
            model.setValueAt(model.getValueAt(0,icon).toString().replace("icon.zariche_crossbow_2","icon.test_new"),0,icon);
            EngineSupport.save(task(), CHRONICLE, f, f, dec, enc, desc, model.getText(), true);
            check(model.getText().equals(EngineSupport.decode(task(), CHRONICLE, f)),"edited roundtrip");
            check(Files.exists(dir.resolve("Weapongrp.dat.bak")),"backup");
            check(Files.exists(dir.resolve("L2GameDataName.dat.bak")),"dictionary backup");
            byte[] goodDat = Files.readAllBytes(f.toPath());
            byte[] goodDictionary = Files.readAllBytes(dir.resolve("L2GameDataName.dat"));
            boolean rejected = false;
            try { EngineSupport.save(task(), CHRONICLE, f, f, dec, enc, desc, model.getText().replace("weight=1580", "weight=invalid"), true); }
            catch (Exception expected) { rejected = true; }
            check(rejected && java.util.Arrays.equals(goodDat, Files.readAllBytes(f.toPath())) && java.util.Arrays.equals(goodDictionary, Files.readAllBytes(dir.resolve("L2GameDataName.dat"))), "invalid edit must not change originals");
            Path other = Files.createDirectory(dir.resolve("other")); File out = other.resolve("Weapongrp.dat").toFile();
            EngineSupport.save(task(), CHRONICLE, f, out, dec, enc, desc, model.getText(), true);
            check(model.getText().equals(EngineSupport.decode(task(),CHRONICLE,out)),"save as roundtrip");
            Files.delete(other.resolve("L2GameDataName.dat"));
            String unresolved = EngineSupport.decode(task(), CHRONICLE, out);
            check(unresolved.contains("<StrID:"),"missing dictionary fallback");
            check(model.getText().equals(EngineSupport.decode(task(),CHRONICLE,f)),"cache reset");
            System.out.println("ENGINE PASS");
        } finally { try(var files=Files.walk(dir)) { for(var p:files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p); } }
    }
}
