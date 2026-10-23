package com.fasterxml.jackson.core;

import java.io.Closeable;

public abstract class JsonParser implements Closeable {

    public abstract int getTextLength();
}
