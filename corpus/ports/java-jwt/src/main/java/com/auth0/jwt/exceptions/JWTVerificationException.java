package com.auth0.jwt.exceptions;

import org.jspecify.annotations.Nullable;

/**
 * Parent to all the exception thrown while verifying a JWT.
 */
public class JWTVerificationException extends RuntimeException {
    public JWTVerificationException(String message) {
        this(message, null);
    }

    public JWTVerificationException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }
}
