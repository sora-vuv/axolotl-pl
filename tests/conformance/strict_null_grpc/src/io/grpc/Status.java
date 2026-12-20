package io.grpc;

/** The parts of grpc-java's Status that strict mode's table names; grpc annotates only what may be null. */
public final class Status {
    public static final Status NOT_FOUND = new Status("NOT_FOUND", null);

    private final String code;
    private final String description;

    private Status(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public static Status fromThrowable(Throwable t) {
        return t instanceof StatusRuntimeException e ? e.getStatus() : new Status("UNKNOWN", null);
    }

    public Status withDescription(String description) {
        return new Status(code, description);
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public StatusRuntimeException asRuntimeException() {
        return new StatusRuntimeException(this);
    }
}
