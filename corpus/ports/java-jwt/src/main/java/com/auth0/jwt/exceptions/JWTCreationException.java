package com.auth0.jwt.exceptions;

import org.jspecify.annotations.Nullable;

/**
 * The exception that is thrown when a JWT cannot be created.
 */
public class JWTCreationException extends RuntimeException {
    public JWTCreationException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }
}
