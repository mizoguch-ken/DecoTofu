package ken.mizoguch.ladders;

import com.google.gson.Gson;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless unit tests for {@link LadderBlueprintLayout} and JSON layout persistence.
 */
class LadderBlueprintLayoutTest {

    @Test
    void putGetRemoveClearAndRejectsInvalidInputs() {
        LadderBlueprintLayout layout = new LadderBlueprintLayout();
        assertTrue(layout.isEmpty());
        assertEquals(0, layout.size());
        assertNull(layout.get(1, 1));

        layout.put(1, 2, 120.5, 240.0);
        assertFalse(layout.isEmpty());
        assertEquals(1, layout.size());
        assertEquals(new LadderBlueprintLayout.Position(120.5, 240.0), layout.get(1, 2));

        // Negative indices and non-finite coordinates are ignored
        layout.put(-1, 1, 10.0, 20.0);
        layout.put(1, -1, 10.0, 20.0);
        layout.put(2, 2, Double.NaN, 10.0);
        layout.put(2, 2, 10.0, Double.POSITIVE_INFINITY);
        layout.put(2, 2, Double.NEGATIVE_INFINITY, 10.0);
        assertEquals(1, layout.size());
        assertNull(layout.get(-1, 1));
        assertNull(layout.get(1, -1));
        assertNull(layout.get(2, 2));

        assertFalse(new LadderBlueprintLayout.Position(Double.NaN, 0.0).isFinite());
        assertFalse(new LadderBlueprintLayout.Position(0.0, Double.POSITIVE_INFINITY).isFinite());
        assertTrue(new LadderBlueprintLayout.Position(0.0, -5.0).isFinite());

        // Cell key formatting and parsing
        assertEquals("3,4", LadderBlueprintLayout.cellKey(3, 4));
        assertArrayEquals(new int[] { 3, 4 }, LadderBlueprintLayout.parseCellKey("3,4"));
        assertArrayEquals(new int[] { 3, 4 }, LadderBlueprintLayout.parseCellKey(" 3 , 4 "));
        assertNull(LadderBlueprintLayout.parseCellKey(null));
        assertNull(LadderBlueprintLayout.parseCellKey(""));
        assertNull(LadderBlueprintLayout.parseCellKey("3"));
        assertNull(LadderBlueprintLayout.parseCellKey("3,4,5"));
        assertNull(LadderBlueprintLayout.parseCellKey("-1,2"));
        assertNull(LadderBlueprintLayout.parseCellKey("a,b"));

        // copyFrom creates independent copy and handles null
        LadderBlueprintLayout copy = new LadderBlueprintLayout();
        copy.copyFrom(layout);
        assertEquals(new LadderBlueprintLayout.Position(120.5, 240.0), copy.get(1, 2));
        copy.put(5, 6, 300.0, 400.0);
        assertNull(layout.get(5, 6));

        copy.copyFrom(null);
        assertTrue(copy.isEmpty());

        assertEquals(new LadderBlueprintLayout.Position(120.5, 240.0), layout.remove(1, 2));
        assertTrue(layout.isEmpty());
        layout.put(2, 3, 10.0, 20.0);
        layout.clear();
        assertTrue(layout.isEmpty());
    }

    @Test
    void shiftsCoordinatesOnRowAndColumnInsertRemove() {
        LadderBlueprintLayout layout = new LadderBlueprintLayout();
        layout.put(1, 1, 100.0, 100.0);
        layout.put(2, 2, 200.0, 200.0);
        layout.put(3, 3, 300.0, 300.0);

        layout.onInsertRow(2);
        assertEquals(new LadderBlueprintLayout.Position(100.0, 100.0), layout.get(1, 1));
        assertNull(layout.get(2, 2));
        assertEquals(new LadderBlueprintLayout.Position(200.0, 200.0), layout.get(2, 3));
        assertEquals(new LadderBlueprintLayout.Position(300.0, 300.0), layout.get(3, 4));

        layout.onRemoveRow(3);
        assertNull(layout.get(2, 3));
        assertEquals(new LadderBlueprintLayout.Position(300.0, 300.0), layout.get(3, 3));
        assertEquals(2, layout.size());

        layout.onInsertColumn(2);
        assertEquals(new LadderBlueprintLayout.Position(100.0, 100.0), layout.get(1, 1));
        assertNull(layout.get(3, 3));
        assertEquals(new LadderBlueprintLayout.Position(300.0, 300.0), layout.get(4, 3));

        layout.onRemoveColumn(1);
        assertNull(layout.get(1, 1));
        assertEquals(new LadderBlueprintLayout.Position(300.0, 300.0), layout.get(3, 3));
        assertEquals(1, layout.size());
    }

    @Test
    void jsonRoundTripOmitsWhenEmptyAndPreservesWhenPresent() {
        Gson gson = new Gson();
        LadderBlueprintLayout empty = new LadderBlueprintLayout();
        assertNull(empty.toJsonMap());

        LadderJsonLadder jsonEmpty = new LadderJsonLadder(1, "main", 10, 10);
        jsonEmpty.setBlueprintLayout(empty.toJsonMap());
        String emptyJson = gson.toJson(jsonEmpty);
        assertFalse(emptyJson.contains("blueprintLayout"));

        LadderBlueprintLayout populated = new LadderBlueprintLayout();
        populated.put(3, 2, 512.0, 256.0);
        populated.put(1, 1, 64.0, 48.0);
        populated.put(2, 1, 334.0, 48.0);

        LadderJsonLadder jsonPopulated = new LadderJsonLadder(1, "main", 10, 10);
        jsonPopulated.setBlueprintLayout(populated.toJsonMap());
        String encoded = gson.toJson(jsonPopulated);
        assertTrue(encoded.contains("blueprintLayout"));

        LadderJsonLadder decoded = gson.fromJson(encoded, LadderJsonLadder.class);
        assertNotNull(decoded.getBlueprintLayout());

        LadderBlueprintLayout restored = new LadderBlueprintLayout();
        restored.fromJsonMap(decoded.getBlueprintLayout());
        assertEquals(3, restored.size());
        assertEquals(new LadderBlueprintLayout.Position(64.0, 48.0), restored.get(1, 1));
        assertEquals(new LadderBlueprintLayout.Position(334.0, 48.0), restored.get(2, 1));
        assertEquals(new LadderBlueprintLayout.Position(512.0, 256.0), restored.get(3, 2));

        // Invalid JSON entries are filtered safely
        Map<String, LadderBlueprintLayout.Position> dirty = new LinkedHashMap<>();
        dirty.put("bad-key", new LadderBlueprintLayout.Position(10.0, 10.0));
        dirty.put("1,2", new LadderBlueprintLayout.Position(Double.NaN, 10.0));
        dirty.put("2,3", new LadderBlueprintLayout.Position(120.0, 140.0));
        restored.fromJsonMap(dirty);
        assertEquals(1, restored.size());
        assertEquals(new LadderBlueprintLayout.Position(120.0, 140.0), restored.get(2, 3));
    }

    @Test
    void copyFromSelfAndConcurrentCrossCopyDoNotDeadlock() throws Exception {
        LadderBlueprintLayout a = new LadderBlueprintLayout();
        LadderBlueprintLayout b = new LadderBlueprintLayout();
        a.put(1, 1, 10.0, 20.0);
        b.put(2, 2, 30.0, 40.0);

        a.copyFrom(a);
        assertEquals(new LadderBlueprintLayout.Position(10.0, 20.0), a.get(1, 1));

        Thread t1 = new Thread(() -> {
            for (int i = 0; i < 200; i++) {
                a.copyFrom(b);
            }
        });
        Thread t2 = new Thread(() -> {
            for (int i = 0; i < 200; i++) {
                b.copyFrom(a);
            }
        });
        t1.start();
        t2.start();
        t1.join(5000);
        t2.join(5000);
        assertFalse(t1.isAlive(), "t1 deadlocked in copyFrom");
        assertFalse(t2.isAlive(), "t2 deadlocked in copyFrom");
    }
}
