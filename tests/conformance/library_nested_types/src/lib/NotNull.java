package lib;

/** As Bean Validation's constraints, with the nested `List` that repeats them. */
public @interface NotNull {
    @interface List {
        NotNull[] value();
    }
}
