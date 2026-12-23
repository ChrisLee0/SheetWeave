package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import static org.junit.Assert.*;

/** Independent ZIP and BIFF12 decoding for generated-file assertions. */
final class WorkbookParts {
    private WorkbookParts() {}

    static String xml(Map<String,byte[]> parts, String name) {
        assertTrue(name, parts.containsKey(name));
        return new String(parts.get(name), StandardCharsets.UTF_8);
    }

    static Map<String,byte[]> unzip(byte[] file) throws IOException {
        Map<String,byte[]> result = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file))) {
            ZipEntry entry;
            byte[] buffer = new byte[4096];
            while ((entry = zip.getNextEntry())!=null) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                int n;
                while ((n=zip.read(buffer))!=-1) out.write(buffer,0,n);
                assertNull(result.put(entry.getName(),out.toByteArray()));
            }
        }
        return result;
    }

    // Independent BIFF12 decoder. Traverse every record, including records we don't assert on.
    static int variable(ByteBuffer input) {
        int n=0;
        for (int shift=0;shift<28;shift+=7) {
            byte b=input.get();
            n|=(b&127)<<shift;
            if (b>=0) return n;
        }
        throw new AssertionError("Invalid record length");
    }

    static List<ByteBuffer> records(byte[] data, int id) {
        List<ByteBuffer> result=new ArrayList<>();
        ByteBuffer input=ByteBuffer.wrap(data);
        while (input.hasRemaining()) {
            int type=variable(input), length=variable(input);
            if (type==id) {
                ByteBuffer record=input.slice().order(ByteOrder.LITTLE_ENDIAN);
                record.limit(length);
                result.add(record);
            }
            input.position(input.position()+length);
        }
        return result;
    }

    static ByteBuffer one(byte[] data, int id) {
        List<ByteBuffer> records=records(data,id);
        assertEquals("record "+id,1,records.size());
        return records.get(0);
    }

    static String text(ByteBuffer b, int offset) {
        b.position(offset);
        byte[] raw=new byte[b.getInt()*2];
        b.get(raw);
        return new String(raw,StandardCharsets.UTF_16LE);
    }
}
