package tools.jackson.databind.type;

import tools.jackson.databind.JavaType;

public class TypeFactory {

    public JavaType constructParametricType(Class<?> parametrized, Class<?> parameter) {
        return new JavaType();
    }
}
