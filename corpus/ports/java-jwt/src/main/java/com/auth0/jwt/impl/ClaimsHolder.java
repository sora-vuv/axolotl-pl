package com.auth0.jwt.impl;

import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The ClaimsHolder class is just a wrapper for the Map of Claims used for building a JWT.
 */
public abstract class ClaimsHolder {
    private Map<String, @Nullable Object> claims;

    protected ClaimsHolder(@Nullable Map<String, @Nullable Object> claims) {
        this.claims = claims == null ? new HashMap<>() : claims;
    }

    Map<String, @Nullable Object> getClaims() {
        return claims;
    }
}
