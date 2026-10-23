package app;

import java.util.List;

// An array view of the values given by a default method, as in a port of commons-cli's Option.
public interface Values {
    List<String> valuesList();

    default String[] getValues() {
        return valuesList().toArray(new String[0]);
    }
}
