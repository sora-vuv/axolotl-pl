package org.jboss.logging;

// Stands in for JBoss Logging's class of the same name.
public abstract class Logger {
    public static Logger getLogger(String name) {
        throw new UnsupportedOperationException();
    }

    public abstract void info(Object message);
}
