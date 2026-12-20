package io.micronaut.core.beans;

public interface BeanIntrospection<T> {

    static <T2> BeanIntrospection<T2> getIntrospection(Class<T2> type) {
        return null;
    }
}
