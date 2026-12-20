package com.auth0.jwt.impl;

import com.auth0.jwt.exceptions.JWTDecodeException;
import com.auth0.jwt.interfaces.Claim;
import java.lang.reflect.Array;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The array method of {@link Claim}, which Axolotl cannot declare: it has the elements of {@code asList} in an array
 * of the class, and is implemented by the Axolotl class {@code JsonNodeClaim}.
 */
public interface ClaimArrays extends Claim {

    @Override
    @SuppressWarnings("unchecked")
    default <T> T @Nullable [] asArray(Class<T> clazz) throws JWTDecodeException {
        List<T> list = asList(clazz);
        if (list == null) {
            return null;
        }
        return list.toArray((T[]) Array.newInstance(clazz, list.size()));
    }
}
