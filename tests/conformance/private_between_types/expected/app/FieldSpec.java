package app;
import axl.lang.*;
import org.jspecify.annotations.*;

@NullMarked public final class FieldSpec {
    public final String name;
    private final int tag;
    private FieldSpec(String name, int tag) {
        this.name = name;
        this.tag = tag;
    }
    private String describe() {
        return name + "#" + tag;
    }
    public Builder toBuilder() {
        return new Builder(name).tagged(tag);
    }
    public String peek(Builder other) {
        Nulls.param(other, "other");
        return other.draft + other.size();
    }
    public static Builder builder(String name) {
        Nulls.param(name, "name");
        return new Builder(name);
    }
    public static final class Builder {
        private final String name;
        private String draft;
        private int tag;
        private Builder(String name) {
            this.name = name;
            this.draft = "draft";
            this.tag = 0;
        }
        private int size() {
            return name.length();
        }
        public Builder tagged(int value) {
            tag = value;
            return this;
        }
        public FieldSpec build() {
            return new FieldSpec(name, tag);
        }
        public String describe(FieldSpec spec) {
            Nulls.param(spec, "spec");
            return spec.describe() + "/" + spec.tag;
        }
    }
}
