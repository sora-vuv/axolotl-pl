package model;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public record Person(String name) {
    /** Creates the record, checking the values of its fields. */
    public Person {
        Nulls.param(name, "name");
    }
    /**
     * Returns a copy with {@code name} set to the given value.
     *
     * @param name the new value
     * @return the copy
     */
    public Person withName(String name) {
        return new Person(name);
    }
}
