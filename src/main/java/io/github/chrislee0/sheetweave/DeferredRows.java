package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** Keep a compressed prefix of a large XLSB sheet until its dimensions are known.
 * Used only for memory and staged delivery. Never opened for a direct stream. */
final class DeferredRows implements AutoCloseable {
    private ByteArrayOutputStream memory;
    private Path file;
    private OutputStream compressed;

    OutputStream open(SheetWeave.Mode mode, Path directory) {
        try {
            OutputStream target;
            if (mode==SheetWeave.Mode.MEMORY) {
                target=memory=new ByteArrayOutputStream();
            } else {
                file=TempWorkbook.createFile(directory, ExcelFormat.XLSB);
                target=new BufferedOutputStream(Files.newOutputStream(file));
            }
            return compressed=new DeflaterOutputStream(target);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    void replay(OutputStream destination) {
        try {
            compressed.close();
            compressed=null;
            try (InputStream input=new InflaterInputStream(file==null
                    ? new ByteArrayInputStream(memory.toByteArray()) : new BufferedInputStream(Files.newInputStream(file)))) {
                byte[] buffer=new byte[32768];
                int n;
                while ((n=input.read(buffer))!=-1) destination.write(buffer,0,n);
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    @Override public void close() {
        try {
            try {
                if (compressed!=null) compressed.close();
            } finally {
                memory=null;
                if (file!=null) TempWorkbook.remove(file);
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
