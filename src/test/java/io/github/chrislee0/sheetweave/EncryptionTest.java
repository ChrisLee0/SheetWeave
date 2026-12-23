package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class EncryptionTest {
    private static final String XML="<sw:workbook xmlns:sw='urn:sheetweave'>"
        +"<sw:sheet name='Orders' auto-filter='true' protect='true'>"
        +"<sw:text>Private item</sw:text></sw:sheet></sw:workbook>";

    @Test public void encryptedTemplateInEveryMode() throws Exception {
        Path directory=Files.createTempDirectory("sw-encrypted");
        try {
            CompiledTemplate plan=SheetWeave.create().template(XML).compile();
            for (ExcelFormat format:ExcelFormat.values()) {
                byte[] previous=null;
                for (SheetWeave.Mode mode:SheetWeave.Mode.values()) {
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    plan.render().format(format).mode(mode).encrypt("test-only").tempDirectory(directory).writeTo(out);
                    byte[] file=out.toByteArray();
                    assertEquals(0,file.length%512);
                    assertEquals(0xd0,file[0]&255);
                    assertEquals(0xcf,file[1]&255);
                    String data=new String(file,StandardCharsets.ISO_8859_1);
                    assertTrue(data.contains("encryptedHmacValue") && data.contains("keyBits='256'"));
                    assertFalse(data.contains("test-only") || data.contains("Private item"));
                    assertFalse(Arrays.equals(previous,file));
                    previous=file;
                }
            }
        } finally { Files.delete(directory); } // also checks for leftover temporary files
    }

    @Test public void generatorFailureNeverDeliversPartialPackage() throws Exception {
        Path dir=Files.createTempDirectory("sw-abort");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try {
            ExcelFormat.XLSX.writeEncrypted(out,"test",dir,book -> {
                book.sheet("Test").row("A");
                throw new IOException("cancelled");
            });
            fail();
        } catch (IOException expected) { assertEquals("cancelled",expected.getMessage()); }
        finally { Files.delete(dir); }
        assertEquals(0,out.size());
    }

    @Test public void destinationFailureCleansUp() throws Exception {
        Path dir=Files.createTempDirectory("sw-interrupted");
        try {
            ExcelFormat.XLSB.writeEncrypted(new OutputStream() {
                @Override public void write(int value) throws IOException { throw new IOException("disconnect"); }
            },"test",dir,book -> book.sheet("Orders").row("Item"));
            fail();
        } catch (IOException e) { assertEquals("disconnect",e.getMessage()); }
        finally { Files.delete(dir); }
    }

    @Test public void noSilentFallbackOnMissingPassword() {
        for (String password:new String[]{null,"",String.join("",Collections.nCopies(256,"a"))}) {
            try { SheetWeave.create().encrypt(password); fail(); }
            catch (SheetWeaveException expected) { assertTrue(expected.getMessage().contains("password")); }
        }
    }
}
