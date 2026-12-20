package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;

@NullMarked public final class Main {
    private Main() {}
    @Entity public static final class Shelf {
        public @Nullable Long id;
        public final String name;
        public int count;
        public final boolean open;
        private final String owner;
        public final String label;
        public Shelf(@Nullable Long id, String name, int count, boolean open, String owner) {
            Nulls.param(name, "name");
            Nulls.param(owner, "owner");
            this.id = id;
            this.name = name;
            this.count = count;
            this.open = open;
            this.owner = owner;
            this.label = name + "!";
        }
        @SuppressWarnings({"NullAway", "ProtectedMembersInFinalClass"}) protected Shelf() {
            this.name = null;
            this.open = false;
            this.owner = null;
            this.label = null;
        }
        public String owned() {
            return owner;
        }
    }
    @Embeddable public static final class Size {
        public final double width;
        public final double height;
        public Size(double width, double height) {
            this.width = width;
            this.height = height;
        }
        @SuppressWarnings({"NullAway", "ProtectedMembersInFinalClass"}) protected Size() {
            this.width = 0;
            this.height = 0;
        }
    }
    @Entity public static final class Room {
        public @Nullable Long id;
        public String name;
        public Room(@Nullable Long id, String name) {
            Nulls.param(name, "name");
            this.id = id;
            this.name = name;
        }
        public Room() {
            this(null, "hall");
        }
    }
    @Entity public static final class Tag {
        public String name = "new";
    }
    public static void main(String[] args) {
        System.out.println(Jpa.created(Shelf.class));
        System.out.println(Jpa.created(Size.class));
        System.out.println(Jpa.created(Room.class));
        System.out.println(Jpa.created(Tag.class));
        final var shelf = new Shelf(1L, "fiction", 3, true, "ann");
        System.out.println(shelf.label + " " + shelf.owned() + " " + new Room().name);
    }
}
