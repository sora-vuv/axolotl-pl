package app;

import jakarta.enterprise.context.NormalScope;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// A scope of the build's own, normal because it carries @NormalScope, as Quarkus's own scopes do.
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@NormalScope
public @interface Tenant {}
