package lib;

@CheckReturnValue
public final class Status {
    public static final Status OK = new Status("");

    private final String description;

    private Status(String description) {
        this.description = description;
    }

    public Status withDescription(String description) {
        return new Status(description);
    }

    public String description() {
        return description;
    }
}
