package ken.mizoguch.ladders;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stores optional manual Blueprint canvas coordinates keyed by ladder grid cell
 * ({@code "col,row"}) and keeps them aligned across grid row/column insertions and removals.
 */
public final class LadderBlueprintLayout {

    public record Position(double x, double y) {
        public boolean isFinite() {
            return Double.isFinite(x) && Double.isFinite(y);
        }
    }

    private final Map<String, Position> positions_ = new LinkedHashMap<>();

    LadderBlueprintLayout() {
    }

    static String cellKey(int col, int row) {
        return col + "," + row;
    }

    static int[] parseCellKey(String key) {
        if ((key == null) || key.isEmpty()) {
            return null;
        }
        int comma = key.indexOf(',');
        if ((comma <= 0) || (comma >= (key.length() - 1)) || (key.indexOf(',', comma + 1) >= 0)) {
            return null;
        }
        try {
            int col = Integer.parseInt(key.substring(0, comma).trim());
            int row = Integer.parseInt(key.substring(comma + 1).trim());
            if ((col < 0) || (row < 0)) {
                return null;
            }
            return new int[] { col, row };
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    synchronized Position get(int col, int row) {
        if ((col < 0) || (row < 0)) {
            return null;
        }
        return positions_.get(cellKey(col, row));
    }

    synchronized void put(int col, int row, double x, double y) {
        if ((col < 0) || (row < 0) || !Double.isFinite(x) || !Double.isFinite(y)) {
            return;
        }
        positions_.put(cellKey(col, row), new Position(x, y));
    }

    synchronized Position remove(int col, int row) {
        if ((col < 0) || (row < 0)) {
            return null;
        }
        return positions_.remove(cellKey(col, row));
    }

    synchronized void clear() {
        positions_.clear();
    }

    synchronized boolean isEmpty() {
        return positions_.isEmpty();
    }

    synchronized int size() {
        return positions_.size();
    }

    void copyFrom(LadderBlueprintLayout other) {
        if (other == this) {
            return;
        }
        Map<String, Position> snapshot;
        if (other == null) {
            snapshot = null;
        } else {
            synchronized (other) {
                snapshot = new LinkedHashMap<>(other.positions_);
            }
        }
        synchronized (this) {
            positions_.clear();
            if (snapshot != null) {
                fromJsonMap(snapshot);
            }
        }
    }

    synchronized Map<String, Position> toJsonMap() {
        if (positions_.isEmpty()) {
            return null;
        }
        List<Map.Entry<int[], Position>> entries = new ArrayList<>();
        for (Map.Entry<String, Position> entry : positions_.entrySet()) {
            int[] coords = parseCellKey(entry.getKey());
            Position pos = entry.getValue();
            if ((coords != null) && (pos != null) && pos.isFinite()) {
                entries.add(Map.entry(coords, pos));
            }
        }
        if (entries.isEmpty()) {
            return null;
        }
        entries.sort(Comparator.comparingInt((Map.Entry<int[], Position> e) -> e.getKey()[1])
                .thenComparingInt(e -> e.getKey()[0]));
        Map<String, Position> out = new LinkedHashMap<>();
        for (Map.Entry<int[], Position> entry : entries) {
            int[] coords = entry.getKey();
            out.put(cellKey(coords[0], coords[1]), entry.getValue());
        }
        return Collections.unmodifiableMap(out);
    }

    synchronized void fromJsonMap(Map<String, Position> map) {
        positions_.clear();
        if ((map == null) || map.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Position> entry : map.entrySet()) {
            int[] coords = parseCellKey(entry.getKey());
            Position pos = entry.getValue();
            if ((coords != null) && (pos != null) && pos.isFinite()) {
                positions_.put(cellKey(coords[0], coords[1]), pos);
            }
        }
    }

    synchronized void onInsertRow(int insertedRow) {
        if ((insertedRow < 0) || positions_.isEmpty()) {
            return;
        }
        Map<String, Position> updated = new LinkedHashMap<>();
        for (Map.Entry<String, Position> entry : positions_.entrySet()) {
            int[] coords = parseCellKey(entry.getKey());
            if (coords != null) {
                int newRow = (coords[1] >= insertedRow) ? (coords[1] + 1) : coords[1];
                updated.put(cellKey(coords[0], newRow), entry.getValue());
            }
        }
        positions_.clear();
        positions_.putAll(updated);
    }

    synchronized void onRemoveRow(int removedRow) {
        if ((removedRow < 0) || positions_.isEmpty()) {
            return;
        }
        Map<String, Position> updated = new LinkedHashMap<>();
        for (Map.Entry<String, Position> entry : positions_.entrySet()) {
            int[] coords = parseCellKey(entry.getKey());
            if (coords != null) {
                if (coords[1] == removedRow) {
                    continue;
                }
                int newRow = (coords[1] > removedRow) ? (coords[1] - 1) : coords[1];
                updated.put(cellKey(coords[0], newRow), entry.getValue());
            }
        }
        positions_.clear();
        positions_.putAll(updated);
    }

    synchronized void onInsertColumn(int insertedCol) {
        if ((insertedCol < 0) || positions_.isEmpty()) {
            return;
        }
        Map<String, Position> updated = new LinkedHashMap<>();
        for (Map.Entry<String, Position> entry : positions_.entrySet()) {
            int[] coords = parseCellKey(entry.getKey());
            if (coords != null) {
                int newCol = (coords[0] >= insertedCol) ? (coords[0] + 1) : coords[0];
                updated.put(cellKey(newCol, coords[1]), entry.getValue());
            }
        }
        positions_.clear();
        positions_.putAll(updated);
    }

    synchronized void onRemoveColumn(int removedCol) {
        if ((removedCol < 0) || positions_.isEmpty()) {
            return;
        }
        Map<String, Position> updated = new LinkedHashMap<>();
        for (Map.Entry<String, Position> entry : positions_.entrySet()) {
            int[] coords = parseCellKey(entry.getKey());
            if (coords != null) {
                if (coords[0] == removedCol) {
                    continue;
                }
                int newCol = (coords[0] > removedCol) ? (coords[0] - 1) : coords[0];
                updated.put(cellKey(newCol, coords[1]), entry.getValue());
            }
        }
        positions_.clear();
        positions_.putAll(updated);
    }
}
