package lib;

public class LocalBuilder extends ForwardingBuilder<LocalBuilder> {

    public static LocalBuilder forName(String name) {
        return new LocalBuilder();
    }

    /** A factory that gives the builder with a wildcard, as grpc's `ManagedChannelBuilder.forAddress`. */
    public static BaseBuilder<Mapper, ?> forAddress(String host) {
        return new LocalBuilder();
    }

    @Override
    public Mapper build() {
        return new Mapper();
    }
}
