package io.github.chrislee0.sheetweave;

import java.io.*;

/** Read a completed, in-memory spool without copying its backing array. */
final class ReplayBuffer extends ByteArrayOutputStream {
    InputStream read() { return new ByteArrayInputStream(buf, 0, count); }
}
