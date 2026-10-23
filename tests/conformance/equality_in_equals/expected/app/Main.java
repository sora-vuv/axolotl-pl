package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class Main {
    private Main() {}
    public static final class Version {
        public final int major;
        public final String label;
        public Version(int major, String label) {
            Nulls.param(label, "label");
            this.major = major;
            this.label = label;
        }
        @Override public boolean equals(
                @Nullable Object other) {
            if (this == other) {
                return true;
            }
            return other instanceof Version other$1 && major == other$1.major && label.equals(other$1.label);
        }
        @Override public int hashCode() {
            return major + label.hashCode();
        }
        public boolean same(Version that) {
            Nulls.param(that, "that");
            return this.equals(that);
        }
    }
    public static void main(String[] args) {
        final var a = new Version(1, "x");
        System.out.println(a.same(a));
        System.out.println(a.equals(new Version(1, "x")));
        System.out.println(a.equals(new Version(2, "x")));
        System.out.println(a.equals(new Version(1, "x")));
        System.out.println(a.same(new Version(1, "x")));
        System.out.println(!a.equals(new Version(1, "y")));
    }
}
