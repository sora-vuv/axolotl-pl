package io.grpc;

public abstract class ManagedChannelBuilder<T extends ManagedChannelBuilder<T>> {

    public static ManagedChannelBuilder<?> forAddress(String host, int port) {
        return new Plain();
    }

    @SuppressWarnings("unchecked")
    public T usePlaintext() {
        return (T) this;
    }

    public abstract ManagedChannel build();

    static final class Plain extends ManagedChannelBuilder<Plain> {
        @Override
        public ManagedChannel build() {
            return new ManagedChannel();
        }
    }
}
