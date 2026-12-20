package io.quarkus.hibernate.orm.panache;

import java.util.List;

// Stands in for Panache's class of the same name, whose static methods Panache generates into each entity.
public abstract class PanacheEntityBase {

    public static <T extends PanacheEntityBase> PanacheQuery<T> find(String query, Object... params) {
        throw new UnsupportedOperationException();
    }

    public static <T extends PanacheEntityBase> PanacheQuery<T> findAll() {
        throw new UnsupportedOperationException();
    }

    public static <T extends PanacheEntityBase> List<T> list(String query, Object... params) {
        throw new UnsupportedOperationException();
    }

    public static <T extends PanacheEntityBase> List<T> listAll() {
        throw new UnsupportedOperationException();
    }

    public static <T extends PanacheEntityBase> T findById(Object id) {
        throw new UnsupportedOperationException();
    }

    public static long count() {
        throw new UnsupportedOperationException();
    }

    public void persist() {
        throw new UnsupportedOperationException();
    }
}
