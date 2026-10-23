package legacy;

import java.util.Optional;
import java.util.OptionalInt;

public class Store {

    public Optional<String> find(String key) {
        return Optional.empty();
    }

    public OptionalInt count() {
        return OptionalInt.empty();
    }

    public String name() {
        return null;
    }
}
