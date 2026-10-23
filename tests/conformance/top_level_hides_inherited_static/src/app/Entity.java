package app;

// As Panache's PanacheEntityBase: static methods that each entity inherits.
public abstract class Entity {
    public static long count() {
        return 0;
    }

    public static long count(String query) {
        return 0;
    }
}
