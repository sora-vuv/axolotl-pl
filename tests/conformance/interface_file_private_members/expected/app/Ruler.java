package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import app.Ruler$Private.Foot;
import app.Ruler$Private.Hidden;
import static app.Ruler$Private.reveal;
import static app.Ruler.*;

@NullMarked public interface Ruler {
    int length();
    public static final class Metre implements Ruler {
        private final int scale;
        public Metre(int scale) {
            this.scale = scale;
        }
        private int base() {
            return 100;
        }
        @Override public int length() {
            return base() * scale;
        }
        public int twin(Metre other) {
            Nulls.param(other, "other");
            return other.scale + other.base();
        }
    }
    public static int doubled(Metre m) {
        Nulls.param(m, "m");
        return m.length() * 2;
    }
    public static Ruler feet() {
        return new Foot();
    }
    public static int compare() {
        return new Foot().alike(new Foot());
    }
}

@SuppressWarnings("MultipleTopLevelClasses") @NullMarked final class Ruler$Private {
    private Ruler$Private() {}
    static final class Foot implements Ruler {
        private final int count;
        private Foot(int count) {
            this.count = count;
        }
        public Foot() {
            this(1);
        }
        private int inches() {
            return count * 12;
        }
        @Override public int length() {
            return inches() + new Hidden(count).offset();
        }
        public int alike(Foot other) {
            return other.count + other.inches();
        }
    }
    static final class Hidden {
        private final int seed;
        public Hidden(int seed) {
            this.seed = seed;
        }
        public int offset() {
            return reveal(this) + new Foot(seed).count;
        }
        private int secret() {
            return seed + 1;
        }
    }
    static int reveal(Hidden h) {
        return h.secret();
    }
}
