package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public record Player(String room, List<String> items, int hp, @Nullable String note) {
        /** Creates the record, checking the values of its fields. */
        public Player {
            Nulls.param(room, "room");
            Nulls.elements(items, "items");
        }
        /**
         * Returns a copy with {@code room} set to the given value.
         *
         * @param room the new value
         * @return the copy
         */
        public Player withRoom(String room) {
            return new Player(room, items, hp, note);
        }
        /**
         * Returns a copy with {@code items} set to the given value.
         *
         * @param items the new value
         * @return the copy
         */
        public Player withItems(List<String> items) {
            return new Player(room, items, hp, note);
        }
        /**
         * Returns a copy with {@code hp} set to the given value.
         *
         * @param hp the new value
         * @return the copy
         */
        public Player withHp(int hp) {
            return new Player(room, items, hp, note);
        }
        /**
         * Returns a copy with {@code note} set to the given value.
         *
         * @param note the new value
         * @return the copy
         */
        public Player withNote(@Nullable String note) {
            return new Player(room, items, hp, note);
        }
    }
    public record Box<T extends @Nullable Object>(T value, String label) {
        /** Creates the record, checking the values of its fields. */
        public Box {
            Nulls.param(label, "label");
        }
        /**
         * Returns a copy with {@code value} set to the given value.
         *
         * @param value the new value
         * @return the copy
         */
        public Box<T> withValue(T value) {
            return new Box<>(value, label);
        }
        /**
         * Returns a copy with {@code label} set to the given value.
         *
         * @param label the new value
         * @return the copy
         */
        public Box<T> withLabel(String label) {
            return new Box<>(value, label);
        }
    }
    @SuppressWarnings("EffectivelyPrivate") private record Pair(int left, int right) {
        /**
         * Returns a copy with {@code right} set to the given value.
         *
         * @param right the new value
         * @return the copy
         */
        public Pair withRight(int right) {
            return new Pair(left, right);
        }
    }
    public static Player take(Player p, String item) {
        Nulls.param(p, "p");
        Nulls.param(item, "item");
        final var items = new ArrayList<String>(p.items());
        items.add(item);
        return p.withItems(items);
    }
    public static void main(String[] args) {
        final var start = new Player("hall", List.of(), 10, null);
        final var next = take(start.withRoom("cellar").withHp(start.hp() - 3), "lamp");
        System.out.println(start);
        System.out.println(next);
        System.out.println(next.withNote("tired").withNote(null));
        final var box = new Box<String>("x", "first");
        final Box<String> relabelled = box.withLabel("second");
        System.out.println(relabelled.withValue("y"));
        System.out.println(JavaCaller.hurt(next));
        System.out.println(new Pair(1, 2).withRight(3));
    }
}
