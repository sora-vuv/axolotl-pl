package io.quarkus.hibernate.orm.panache;

import java.util.List;

// Stands in for Panache's interface of the same name.
public interface PanacheQuery<Entity> {
    <T extends Entity> PanacheQuery<T> page(int index, int size);

    <T extends Entity> List<T> list();

    <T extends Entity> T firstResult();

    long count();
}
