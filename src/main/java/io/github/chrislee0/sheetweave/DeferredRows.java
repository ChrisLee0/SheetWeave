package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** Keep a compressed prefix of a large XLSB sheet until its dimensions are known.
 * Used only for memory and staged delivery. Never opened for a direct stream. */
final class DeferredRows implements AutoCloseable {
    private ReplayBuffer memory;
    private Path file;
    private OutputStream compressed;

    OutputStream open(SheetWeave.Mode mode, Path directory) {
        try {
            OutputStream target;
            if (mode==SheetWeave.Mode.MEMORY) {
                target=memory=new ReplayBuffer();
            } else {
                file=TempWorkbook.createFile(directory, ExcelFormat.XLSB);
                target=new BufferedOutputStream(Files.newOutputStream(file));
            }
            return compressed=new DeflaterOutputStream(target);
        } catch (IOException e) { throw new WriterFailure(e); }
    }

    void replay(OutputStream destination, WorkbookWriter book) {
        try {
            compressed.close();
            compressed=null;
            try (InputStream input=new InflaterInputStream(file==null
                    ? memory.read() : new BufferedInputStream(Files.newInputStream(file)))) {
                byte[] buffer=new byte[32768];
                int n;
                while ((n=input.read(buffer))!=-1) { book.checkpoint(); destination.write(buffer,0,n); }
            }
        } catch (IOException e) { throw new WriterFailure(e); }
    }

    @Override public void close() {
        try {
            try {
                if (compressed!=null) compressed.close();
            } finally {
                memory=null;
                if (file!=null) TempWorkbook.remove(file);
            }
        } catch (IOException e) { throw new WriterFailure(e); }
    }
}
