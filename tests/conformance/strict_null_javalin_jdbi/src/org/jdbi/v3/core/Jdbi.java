package org.jdbi.v3.core;

import org.jdbi.v3.core.extension.ExtensionCallback;

public class Jdbi {

    public static Jdbi create(String url) {
        return new Jdbi();
    }

    public <R, X extends Exception> R withHandle(HandleCallback<R, X> callback) throws X {
        return callback.withHandle(new Handle());
    }

    public <X extends Exception> void useHandle(HandleConsumer<X> consumer) throws X {
        consumer.useHandle(new Handle());
    }

    public <R, E, X extends Exception> R withExtension(Class<E> extensionType, ExtensionCallback<R, E, X> callback) throws X {
        return null;
    }

    public <E> E onDemand(Class<E> extensionType) {
        return null;
    }
}
