package org.jdbi.v3.core.result;

import java.util.List;
import java.util.Optional;

public interface ResultIterable<T> {

    List<T> list();

    Optional<T> findOne();

    T one();
}
