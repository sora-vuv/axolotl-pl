package lib.json;

import lib.json.core.Reader;

public class Mapper {

    public Reader readerFor(Class<?> type) {
        return new Reader();
    }

    public String version() {
        return "1";
    }

    @Nullable
    public String find(String name) {
        return null;
    }
}
