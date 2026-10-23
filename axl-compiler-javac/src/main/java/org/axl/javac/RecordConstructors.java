package org.axl.javac;

import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.tools.javac.code.Attribute;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.TargetType;
import com.sun.tools.javac.code.TypeAnnotationPosition;
import com.sun.tools.javac.util.ListBuffer;
import java.util.IdentityHashMap;
import java.util.Map;
import javax.lang.model.element.ElementKind;

/**
 * javac 21 positions the annotation of a type argument of a compact constructor's parameter, the `@Nullable` of
 * `List<@Nullable String> items`, on the field instead of on the parameter. The constructor in the class file then reads
 * as `Box(List<String>)` for every other compilation, javac's, Error Prone's and NullAway's, which reject a
 * `List<@Nullable String>` passed to it. The positions are corrected before the class is written.
 */
final class RecordConstructors implements TaskListener {

    static boolean available() {
        return ModuleLayer.boot().findModule("jdk.compiler")
                .map(m -> m.isExported("com.sun.tools.javac.code", RecordConstructors.class.getModule()))
                .orElse(false);
    }

    @Override
    public void started(TaskEvent event) {
        if (event.getKind() == TaskEvent.Kind.GENERATE && event.getTypeElement() instanceof Symbol.ClassSymbol type
                && type.getKind() == ElementKind.RECORD) {
            for (Symbol member : type.members().getSymbols(s -> s.isConstructor())) {
                moveToParameters((Symbol.MethodSymbol) member);
            }
        }
    }

    private static void moveToParameters(Symbol.MethodSymbol constructor) {
        Map<Attribute.TypeCompound, Attribute.TypeCompound> moved = new IdentityHashMap<>();
        int index = 0;
        for (Symbol.VarSymbol parameter : constructor.params()) {
            ListBuffer<Attribute.TypeCompound> positioned = new ListBuffer<>();
            for (Attribute.TypeCompound annotation : parameter.getRawTypeAttributes()) {
                if (annotation.position.type == TargetType.FIELD) {
                    Attribute.TypeCompound copy = new Attribute.TypeCompound(annotation,
                            TypeAnnotationPosition.methodParameter(annotation.position.location, index));
                    moved.put(annotation, copy);
                    annotation = copy;
                }
                positioned.add(annotation);
            }
            parameter.setTypeAttributes(positioned.toList());
            index++;
        }
        if (!moved.isEmpty()) {
            ListBuffer<Attribute.TypeCompound> all = new ListBuffer<>();
            for (Attribute.TypeCompound annotation : constructor.getRawTypeAttributes()) {
                all.add(moved.getOrDefault(annotation, annotation));
            }
            constructor.setTypeAttributes(all.toList());
        }
    }
}
