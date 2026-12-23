package io.github.chrislee0.sheetweave;

import java.util.Iterator;
import java.util.Map;

/** Open a fresh lazy row sequence per invocation. The caller owns any underlying cursor. */
@FunctionalInterface
public interface Component {
    Iterator<Object[]> rows(Object data, Map<String,Object> context);
}
