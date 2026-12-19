package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.text.ParsePosition;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalQueries;

@NullMarked public final class Import {
    private Import() {}
    public static String parseZone(String text) {
        Nulls.param(text, "text");
        final @Nullable ZoneId zone = DateTimeFormatter.ISO_DATE_TIME.parse(text, TemporalQueries.zoneId());
        return Nulls.or(Nulls.map(zone, $n1 -> $n1.getId()), () -> "UTC");
    }
    public static String extractZone(LocalDateTime start) {
        Nulls.param(start, "start");
        final @Nullable ZoneId zone = TemporalQueries.zoneId().queryFrom(start);
        return Nulls.or(Nulls.map(zone, $n1 -> $n1.getId()), () -> "UTC");
    }
    public static String readDate(String text) {
        Nulls.param(text, "text");
        final @Nullable TemporalAccessor parsed = DateTimeFormatter.ISO_LOCAL_DATE.parseUnresolved(text, new ParsePosition(0));
        return Nulls.<String>or(Nulls.map(parsed, $n1 -> $n1.toString()), () -> "invalid date");
    }
    public static int withPosition(String text) {
        Nulls.param(text, "text");
        return DateTimeFormatter.ISO_LOCAL_DATE.parse(text, new ParsePosition(0)).get(ChronoField.DAY_OF_MONTH);
    }
    public static String withQuery(String text) {
        Nulls.param(text, "text");
        return Nulls.or(Nulls.map(DateTimeFormatter.ISO_DATE_TIME.parse(text).query(TemporalQueries.zoneId()), $n1 -> $n1.getId()), () -> "UTC");
    }
    public static int day(String text) {
        Nulls.param(text, "text");
        final @Nullable Integer day = DateTimeFormatter.ISO_LOCAL_DATE.parse(text, t -> t.get(ChronoField.DAY_OF_MONTH));
        return Nulls.or(day, -1);
    }
    public static String firstOfYear(String text) {
        Nulls.param(text, "text");
        final var date = DateTimeFormatter.ISO_LOCAL_DATE.parseBest(text, t ->
                LocalDate.of(t.get(ChronoField.YEAR), 1, 1),
                TemporalQueries.localDate());
        return Nulls.or(Nulls.map(date, $n1 -> $n1.toString()), () -> "none");
    }
    public static void main(String[] args) {
        final var start = "2025-03-30T09:15";
        System.out.println(parseZone(start + "+02:00[Europe/Berlin]"));
        System.out.println(parseZone(start));
        System.out.println(extractZone(LocalDateTime.parse(start)));
        System.out.println(readDate("bad"));
        System.out.println(withPosition("2025-03-30"));
        System.out.println(withQuery(start));
        System.out.println(day("2025-03-30"));
        System.out.println(firstOfYear("2025-03-30"));
    }
}
