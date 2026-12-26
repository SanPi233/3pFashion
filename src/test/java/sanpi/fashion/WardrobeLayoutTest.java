package sanpi.fashion;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;
import sanpi.fashion.model.ModelSelection;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.Assert.*;

public class WardrobeLayoutTest {
    private YamlConfiguration defaults() throws Exception {
        YamlConfiguration result = new YamlConfiguration();
        try (InputStream stream = getClass().getResourceAsStream("/wardrobe.yml")) {
            assertNotNull(stream);
            result.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        return result;
    }

    @Test public void packagedLayoutIsComplete() throws Exception {
        WardrobeLayout layout = new WardrobeLayout(defaults());
        assertTrue(layout.enabled);
        assertEquals(10, layout.byId.size());
        assertEquals(54, layout.size);
        assertFalse(layout.byPosition.containsKey(layout.recoveryPosition()));
        assertTrue(layout.byPosition.get(20).accepts("body"));
        assertTrue(layout.byId.get("off-hand").accepts("weapon"));
        assertFalse(layout.byId.get("head").accepts("chest"));
        assertFalse(layout.byId.get("head").accepts(null));
        assertFalse(layout.byId.get("effect-1").accepts("Effect"));
        assertTrue(layout.byId.get("effect-2").accepts("effect"));
    }

    @Test public void stableIdCanMoveAndUseCustomCategories() throws Exception {
        YamlConfiguration cfg = defaults();
        cfg.set("slots.back.position", 0);
        cfg.set("slots.back.permission", "test.wings");
        cfg.set("slots.back.accepts", Arrays.asList("back", "仙翼"));
        WardrobeLayout layout = new WardrobeLayout(cfg);
        assertEquals("back", layout.byPosition.get(0).id);
        assertEquals("test.wings", layout.byPosition.get(0).permission);
        assertTrue(layout.byPosition.get(0).accepts("仙翼"));
        assertFalse(layout.byPosition.containsKey(24));
    }

    private void reject(String key, Object value) throws Exception {
        YamlConfiguration cfg = defaults();
        cfg.set(key, value);
        assertThrows(key, IllegalArgumentException.class, () -> new WardrobeLayout(cfg));
    }

    @Test public void rejectInaccessibleOrOverlappingCells() throws Exception {
        reject("rows", 7);
        reject("rows", 1);
        reject("slots.head.position", 20);
        reject("slots.head.position", -1);
        reject("slots.head.position", 53);
        reject("slots.head.position", "13");
        reject("slots.head.position", null);
        reject("slots", null);
    }

    @Test public void rejectEmptyAllowlistAndBadItems() throws Exception {
        reject("slots.weapon.accepts", Collections.emptyList());
        reject("slots.weapon.accepts", "weapon");
        reject("slots.weapon.accepts", Arrays.asList("weapon", 2));
        reject("slots.head.material", "AIR");
        reject("slots.back.material", "not-a-material");
        reject("enabled", "maybe");
        reject("title", "123456789012345678901234567890123");
        reject("slots.head.data", -4);
    }

    @Test public void oldPrioritiesGainSlotsButKeepExistingOrder() {
        List<String> old = Arrays.asList("jw:*", "head", "api:*");
        assertEquals(Arrays.asList("wardrobe:*","jw:*","head","api:*"), WardrobeLayout.withPriority(old));
        assertEquals(3, old.size());
        List<String> custom = Arrays.asList("jw:*","wardrobe:*","head");
        assertEquals(custom, WardrobeLayout.withPriority(custom));
        assertEquals(32, WardrobeLayout.withPriority(Collections.nCopies(32, "head")).size());
    }

    @Test public void hiddenOrRemovedSlotFallsBackToJWAndThenArmor() {
        LinkedHashMap<String,String> sources = new LinkedHashMap<>();
        sources.put("head","helmet");
        sources.put("jw:old:4","crown");
        sources.put("wardrobe:head","cap");
        List<String> priority = WardrobeLayout.withPriority(Arrays.asList("jw:*","head"));
        for (String expected : Arrays.asList("cap","crown","helmet")) {
            Map<String,String> result=ModelSelection.select(sources, s -> "head",priority,2);
            assertEquals(Collections.singletonList(expected),new ArrayList<>(result.values()));
            sources.remove(result.keySet().iterator().next());
        }
    }

    @Test public void leftAndRightHandOverrideOnlyTheirOwnSide() {
        Map<String,String> sources=new LinkedHashMap<>();
        sources.put("main-hand","sword");
        sources.put("off-hand","shield");
        sources.put("wardrobe:off-hand","rose");
        List<String> order=Arrays.asList("wardrobe:*","main-hand","off-hand");
        assertEquals(Arrays.asList("rose","sword"),new ArrayList<>(ModelSelection.select(sources, n->"weapon",order,2).values()));
        sources.put("wardrobe:weapon","other sword");
        assertEquals(Arrays.asList("rose","other sword"),new ArrayList<>(ModelSelection.select(sources, n->"weapon",order,2).values()));
        assertTrue(ModelSelection.isOffHand("wardrobe:off-hand"));
        assertFalse(ModelSelection.isOffHand("api:off-hand"));
    }
}
