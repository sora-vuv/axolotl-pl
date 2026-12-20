package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.List;
import java.util.Map;

@NullMarked public final class Main {
    private Main() {}
    public record Book(String title) {
        /** Creates the record, checking the values of its fields. */
        public Book {
            Nulls.param(title, "title");
        }
        /**
         * Returns a copy with {@code title} set to the given value.
         *
         * @param title the new value
         * @return the copy
         */
        public Book withTitle(String title) {
            return new Book(title);
        }
    }
    public static String typeOf(TypeToken<? extends @Nullable Object> token) {
        Nulls.param(token, "token");
        return token.type().getTypeName();
    }
    public static final TypeToken<List<Book>> books = new TypeToken<List<Book>>() {};
    public static void main(String[] args) {
        System.out.println(typeOf(new TypeToken<Map<String, List<Integer>>>() {}));
        System.out.println(typeOf(books));
        final TypeToken<String> inferred = new TypeToken<>() {};
        System.out.println(typeOf(inferred));
    }
}
