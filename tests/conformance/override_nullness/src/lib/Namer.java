package lib;

import org.jspecify.annotations.NullMarked;

@NullMarked
public interface Namer {

    String name(String definition);
}
