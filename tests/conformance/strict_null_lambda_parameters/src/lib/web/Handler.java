package lib.web;

/** Stands in for Javalin's Handler: no @NullMarked, but its parameter says it is not null. */
public interface Handler {
    void handle(@NotNull StringBuilder context) throws Exception;
}
