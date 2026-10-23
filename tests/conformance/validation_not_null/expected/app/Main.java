package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import jakarta.validation.constraints.NotNull;

@NullMarked public final class Main {
    private Main() {}
    public record Request(@NotNull @Nullable Integer year, @javax.validation.constraints.NotNull(message = "a title") @Nullable String title) {
        /**
         * Returns a copy with {@code year} set to the given value.
         *
         * @param year the new value
         * @return the copy
         */
        public Request withYear(@Nullable Integer year) {
            return new Request(year, title);
        }
        /**
         * Returns a copy with {@code title} set to the given value.
         *
         * @param title the new value
         * @return the copy
         */
        public Request withTitle(@Nullable String title) {
            return new Request(year, title);
        }
    }
    public static void main(String[] args) {
        final var year = Attempts.orThrow(() -> Request.class.getDeclaredField("year"), e -> new IllegalStateException(e));
        final var title = Attempts.orThrow(() -> Request.class.getDeclaredField("title"), e -> new IllegalStateException(e));
        System.out.println(year.isAnnotationPresent(NotNull.class));
        System.out.println(java.util.Objects.requireNonNull(title.getAnnotation(javax.validation.constraints.NotNull.class)).message());
        System.out.println(new Request(null, null));
    }
}
