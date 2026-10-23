package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.List;

@NullMarked public final class Main {
    private Main() {}
    public record Player(String room, List<String> items, int hp, @Nullable String note) {
        public Player {
            Nulls.param(room, "room");
            Nulls.elements(items, "items");
        }
        public Player withRoom(String room) {
            return new Player(room, items, hp, note);
        }
        public Player withItems(List<String> items) {
            return new Player(room, items, hp, note);
        }
        public Player withHp(int hp) {
            return new Player(room, items, hp, note);
        }
        public Player withNote(@Nullable String note) {
            return new Player(room, items, hp, note);
        }
    }
    public record Box<T extends @Nullable Object>(T value, String label) {
        public Box {
            Nulls.param(label, "label");
        }
        public Box<T> withValue(T value) {
            return new Box<>(value, label);
        }
        public Box<T> withLabel(String label) {
            return new Box<>(value, label);
        }
    }
    @SuppressWarnings("EffectivelyPrivate") private record Pair(int left, int right) {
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
