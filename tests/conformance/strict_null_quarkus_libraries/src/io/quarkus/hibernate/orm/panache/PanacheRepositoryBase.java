package io.quarkus.hibernate.orm.panache;

import java.util.List;

// Stands in for Panache's interface of the same name, whose default methods a repository inherits.
public interface PanacheRepositoryBase<Entity, Id> {
    default List<Entity> list(String query, Object... params) {
        throw new UnsupportedOperationException();
    }

    default PanacheQuery<Entity> findAll() {
        throw new UnsupportedOperationException();
    }

    default Entity findById(Id id) {
        throw new UnsupportedOperationException();
    }
}
