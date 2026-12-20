package io.grpc;

public class StatusRuntimeException extends RuntimeException {
    private final Status status;

    public StatusRuntimeException(Status status) {
        this.status = status;
    }

    public final Status getStatus() {
        return status;
    }
}
