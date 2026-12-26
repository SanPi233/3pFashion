package sanpi.fashion;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;

public class LegacyMigrationTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private static void write(Path path,String data)throws Exception {
        Files.createDirectories(path.getParent());
        Files.write(path,data.getBytes(StandardCharsets.UTF_8));
    }
    private static void model(Path dir,String name,String uuid)throws Exception {
        write(dir.resolve(name+".bbmodel"),"{\"name\":\""+uuid+"\",\"elements\":[],\"outliner\":[],\"setting\":{\"type\":\"head\"}}");
    }
    @Test public void legacyMappingsAreReversibleAndSourceIsUnchanged()throws Exception{
        Path root=temp.getRoot().toPath(),old=root.resolve("old"),lib=old.resolve("skin-library"),current=root.resolve("live");
        model(lib,"Blue Wing","0");model(lib,"Halo","1");model(lib,"Same","2");model(lib,"Dawn","3");
        model(current,"Same","2");model(current,"Dawn","4");
        String yaml="item:\n  - '&a头 饰<->Halo'\n  - '同名<->Dawn'\n  - '翅膀<->Blue Wing'\nentity:\n  - '展示 台<->Halo Blue Wing'\n  - '原有<->Halo'\n";
        write(old.resolve("skin.yml"),yaml);
        write(old.resolve("shop.yml"),"Unit: 白金\nPrice:\n  Blue_Wing: 222\n  Missing: 55\n  Dawn: 35\n");
        ModelLibrary primary=new ModelLibrary(current);
        LegacyMigration.Plan p=LegacyMigration.plan(old,lib,primary,Collections.singleton("原有"));
        assertEquals(2,p.copies.size());assertFalse(p.copies.containsKey("Same"));assertFalse(p.copies.containsKey("Dawn"));
        assertEquals("Halo",p.rules.resolve(Arrays.asList("其他","§e头　饰")));
        assertNull(p.rules.resolve(Arrays.asList("头饰","翅膀")));
        assertFalse(p.rules.lore.containsKey("同名"));
        assertEquals(Arrays.asList("Halo","Blue Wing"),p.rules.entities.get("展示台"));
        assertFalse(p.rules.entities.containsKey("原有"));
        assertEquals(1,p.rules.prices.size());assertEquals(Integer.valueOf(222),p.rules.prices.get("Blue Wing"));
        assertEquals("白金",p.rules.unit);
        assertEquals(2,primary.assets.size());assertFalse(Files.exists(root.resolve("stage")));
        p.stage(root.resolve("stage"));p.stage(root.resolve("stage"));
        Path installed=root.resolve("stage").resolve(p.id);
        ModelLibrary overlay=new ModelLibrary(installed.resolve("models"));
        primary.assets.putAll(overlay.assets);
        LegacyRules again=LegacyRules.load(installed.resolve("converted.yml"),primary);
        assertEquals(p.rules.lore,again.lore);assertEquals(p.rules.entities,again.entities);assertEquals(p.rules.prices,again.prices);
        assertEquals(yaml,new String(Files.readAllBytes(old.resolve("skin.yml")),StandardCharsets.UTF_8));
        assertEquals(2,new ModelLibrary(current).assets.size());
        write(old.resolve("shop.yml"),"Price:\n  Blue_Wing: 450\n");
        assertNotEquals(p.id,LegacyMigration.plan(old,lib,new ModelLibrary(current),Collections.singleton("原有")).id);
        write(installed.resolve("models/Halo.bbmodel"),"changed");
        assertThrows(java.io.IOException.class,()->p.stage(root.resolve("stage")));
    }
    @Test public void ambiguousLegacyNamesNeverSelectAnArbitraryModel(){
        Set<String> models=new HashSet<>(Arrays.asList("Hat","A B","A","B","A_B"));
        assertNull(LegacyRules.split("A B",models));assertNull(LegacyRules.split("Hat XX",models));
        assertEquals(Arrays.asList("Hat","A"),LegacyRules.split("Hat A",models));
        YamlConfiguration cfg=new YamlConfiguration();
        cfg.set("item",Arrays.asList("头<->A","&c头<->B","头<->A","bad"));
        cfg.set("Price.A_B",10);cfg.set("Price.Hat",-45);
        LegacyRules rules=LegacyRules.convert(cfg,cfg,models,Collections.emptySet());
        assertTrue(rules.lore.isEmpty());assertTrue(rules.prices.isEmpty());
    }
    @Test public void newShopAlwaysWinsAndLegacyUnitHasNoAutomaticConversion()throws Exception {
        Set<String> models=new HashSet<>(Arrays.asList("A","B","C"));
        Map<String,Integer> old=new HashMap<>();old.put("A",1);old.put("B",2);old.put("C",3);
        YamlConfiguration cfg=new YamlConfiguration();
        cfg.loadFromString("items:\n  - {skin: A, price: 333}\n  - {skin: B, enabled: false}\n");
        assertEquals(1,new ShopCatalog(cfg,models,old).offers.size());
        cfg.set("import-prices-as-points",true);
        ShopCatalog cat=new ShopCatalog(cfg,models,old);
        assertEquals(333,cat.offers.get("A").price);assertFalse(cat.offers.containsKey("B"));
        assertEquals(3,cat.offers.get("C").price);
        cfg.set("preview-seconds",0);assertThrows(IllegalArgumentException.class,()->new ShopCatalog(cfg,models,old));
    }
    @Test public void invalidOrRepeatedPricesRejectReload()throws Exception{
        for(String line:Arrays.asList("price: 0","price: -10","price: 2.0","price: 10000000000","price: '200'","price: 1}\n  - {skin: C, price: 20")){
            YamlConfiguration cfg=new YamlConfiguration();
            cfg.loadFromString("items:\n  - {skin: C, "+line+"}\n");
            assertThrows(IllegalArgumentException.class,()->new ShopCatalog(cfg,Collections.singleton("C"),Collections.emptyMap()));
        }
    }
}
