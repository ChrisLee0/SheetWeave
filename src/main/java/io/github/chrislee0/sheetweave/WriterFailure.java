package io.github.chrislee0.sheetweave;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Unwrap only writer IO failures, preserving all user callback exceptions by identity. */
final class WriterFailure extends UncheckedIOException {
    private static final long serialVersionUID = 1L;
    WriterFailure(IOException cause) { super(cause); }
}
