package app;
import axl.lang.*;
import org.jspecify.annotations.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.util.SimpleAnnotationValueVisitor8;

@NullMarked public final class Main {
    private Main() {}
    public static final class Sizes extends SimpleAnnotationValueVisitor8<String, String> {
        @Override public String visitArray(List<? extends AnnotationValue> values, String name) {
            Nulls.param(values, "values");
            Nulls.param(name, "name");
            return name + values.size();
        }
    }
    public static final class Anything extends SimpleAnnotationValueVisitor8<String, String> {
        @Override public String visitArray(List<? extends javax.lang.model.element.AnnotationValue> values, String name) {
            Nulls.param(values, "values");
            Nulls.param(name, "name");
            return name + "/" + values.size();
        }
    }
    public static final class Names extends ArrayList<String> {
        @Override public boolean addAll(Collection<? extends String> items) {
            Nulls.param(items, "items");
            System.out.println("adding " + items.size());
            return super.addAll(items);
        }
    }
    public static void main(String[] args) {
        System.out.println(new Sizes().visitArray(List.of(), "sizes:"));
        System.out.println(new Anything().visitArray(List.of(), "any"));
        final var names = new Names();
        names.addAll(List.of("a", "b"));
        System.out.println(names);
    }
}
