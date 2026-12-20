package app;

import java.util.HashMap;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class Flipped<A, B> extends HashMap<B, A> {}
