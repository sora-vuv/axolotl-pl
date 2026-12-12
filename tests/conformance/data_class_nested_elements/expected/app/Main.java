package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public record Manifest(List<List<String>> stops,
            Map<String, List<String>> zones,
            @Nullable List<@Nullable Map<String, @Nullable List<Integer>>> notes) {
        private static final class Checks$Manifest {
            static final Nulls.Check stops = Nulls.collectionOf(Nulls.collectionOf(Nulls.REQUIRED));
            static final Nulls.Check zones = Nulls.mapOf(Nulls.REQUIRED, Nulls.collectionOf(Nulls.REQUIRED));
            static final Nulls.Check notes = Nulls.collectionOf(Nulls.orNull(Nulls.mapOf(Nulls.REQUIRED, Nulls.orNull(Nulls.collectionOf(Nulls.REQUIRED)))));
        }
        /** Creates the record, checking the values of its fields. */
        public Manifest {
            Nulls.nested(stops, "stops", Checks$Manifest.stops);
            Nulls.nested(zones, "zones", Checks$Manifest.zones);
            if (notes != null) {
                Nulls.nested(notes, "notes", Checks$Manifest.notes);
            }
        }
        /**
         * Returns a copy with {@code stops} set to the given value.
         *
         * @param stops the new value
         * @return the copy
         */
        public Manifest withStops(List<List<String>> stops) {
            return new Manifest(stops, zones, notes);
        }
        /**
         * Returns a copy with {@code zones} set to the given value.
         *
         * @param zones the new value
         * @return the copy
         */
        public Manifest withZones(Map<String, List<String>> zones) {
            return new Manifest(stops, zones, notes);
        }
        /**
         * Returns a copy with {@code notes} set to the given value.
         *
         * @param notes the new value
         * @return the copy
         */
        public Manifest withNotes(@Nullable List<@Nullable Map<String, @Nullable List<Integer>>> notes) {
            return new Manifest(stops, zones, notes);
        }
    }
    public record Rows<T extends @Nullable Object>(List<List<T>> rows) {
        /** Creates the record, checking the values of its fields. */
        public Rows {
            Nulls.elements(rows, "rows");
        }
        /**
         * Returns a copy with {@code rows} set to the given value.
         *
         * @param rows the new value
         * @return the copy
         */
        public Rows<T> withRows(List<List<T>> rows) {
            return new Rows<>(rows);
        }
    }
    public record Strict<T>(List<List<T>> rows) {
        private static final class Checks$Strict {
            static final Nulls.Check rows = Nulls.collectionOf(Nulls.collectionOf(Nulls.REQUIRED));
        }
        /** Creates the record, checking the values of its fields. */
        public Strict {
            Nulls.nested(rows, "rows", Checks$Strict.rows);
        }
        /**
         * Returns a copy with {@code rows} set to the given value.
         *
         * @param rows the new value
         * @return the copy
         */
        public Strict<T> withRows(List<List<T>> rows) {
            return new Strict<>(rows);
        }
    }
    public static void main(String[] args) {
        Incoming.check();
    }
}
