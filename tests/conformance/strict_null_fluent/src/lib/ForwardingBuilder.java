package lib;

/** A builder base whose self type is bounded by the class it extends, as grpc's ForwardingChannelBuilder2 is. */
public abstract class ForwardingBuilder<B extends BaseBuilder<Mapper, B>> extends BaseBuilder<Mapper, B> {

    @SuppressWarnings("unchecked")
    public B retry() {
        return (B) this;
    }
}
