package app;

// As Quarkus REST's RestResponse.ResponseBuilder: a static factory whose type variable no argument gives.
public final class Builder<T> {
    public static <T> Builder<T> create(String location) {
        return new Builder<>();
    }

    public Builder<T> entity(T entity) {
        return this;
    }

    public Box<T> build() {
        return new Box<>();
    }
}
