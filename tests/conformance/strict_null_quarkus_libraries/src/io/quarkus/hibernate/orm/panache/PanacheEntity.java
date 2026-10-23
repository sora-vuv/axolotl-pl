package io.quarkus.hibernate.orm.panache;

// Stands in for Panache's class of the same name: the id is null until the entity is persisted.
public abstract class PanacheEntity extends PanacheEntityBase {
    public Long id;
}
