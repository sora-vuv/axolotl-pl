package org.axl.javac;

import com.sun.tools.javac.api.BasicJavacTask;
import com.sun.tools.javac.util.JCDiagnostic;
import com.sun.tools.javac.util.Log;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;

/**
 * `v.id` of a record of the classpath that the translator did not know `v` to be: javac says that the field is
 * private, and the messages cannot load the record to tell that it is a component. The error names it as one.
 */
final class RecordComponents extends Log.DiagnosticHandler {

    static final String COMPONENT = " is a component of the record ";

    private final JCDiagnostic.Factory factory;

    RecordComponents(BasicJavacTask task) {
        this.factory = JCDiagnostic.Factory.instance(task.getContext());
        install(Log.instance(task.getContext()));
    }

    @Override
    public void report(JCDiagnostic diagnostic) {
        Object[] args = diagnostic.getArgs();
        if (diagnostic.getCode().endsWith(".report.access") && args.length > 0 && args[0] instanceof VariableElement field
                && field.getEnclosingElement() instanceof TypeElement owner && owner.getKind() == ElementKind.RECORD
                && owner.getRecordComponents().stream().anyMatch(c -> c.getSimpleName().equals(field.getSimpleName()))) {
            prev.report(factory.create(diagnostic.getType(), diagnostic.getDiagnosticSource(), diagnostic.getDiagnosticPosition(),
                    "proc.messager", field.getSimpleName() + COMPONENT + owner.getQualifiedName()));
            return;
        }
        prev.report(diagnostic);
    }
}
