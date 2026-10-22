package lib;

/** A builder whose methods return the builder's own type, as Jackson's MapperBuilder and AssertJ's assertions do. */
public abstract class BaseBuilder<M, B extends BaseBuilder<M, B>> {

    @SuppressWarnings("unchecked")
    public B addModule(String name) {
        return (B) this;
    }

    public abstract M build();
}
