package lib;

public class Mapper {

    public static Builder builder() {
        return new Builder();
    }

    public Mapper copy() {
        return this;
    }

    public Mapper getParent() {
        return null;
    }

    public Mapper findChild(String name) {
        return null;
    }

    @Nullable
    public Mapper fallback() {
        return null;
    }

    public static class Builder extends BaseBuilder<Mapper, Builder> {

        public Builder indent(int spaces) {
            return this;
        }

        @Override
        public Mapper build() {
            return new Mapper();
        }
    }
}
