package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;

@NullMarked public non-sealed interface Conflict extends Delta {
    String reason();
    public record Clash(List<String> lines, String reason) implements Conflict {
        /** Creates the record, checking the values of its fields. */
        public Clash {
            Nulls.elements(lines, "lines");
            Nulls.param(reason, "reason");
        }
        /**
         * Returns a copy with {@code lines} set to the given value.
         *
         * @param lines the new value
         * @return the copy
         */
        public Clash withLines(List<String> lines) {
            return new Clash(lines, reason);
        }
        /**
         * Returns a copy with {@code reason} set to the given value.
         *
         * @param reason the new value
         * @return the copy
         */
        public Clash withReason(String reason) {
            return new Clash(lines, reason);
        }
    }
}
