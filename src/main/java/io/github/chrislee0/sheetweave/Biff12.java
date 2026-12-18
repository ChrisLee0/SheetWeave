package io.github.chrislee0.sheetweave;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import static io.github.chrislee0.sheetweave.SheetWeaveException.check;

/** Little-endian BIFF12 fields and record framing (MS-XLSB section 2.1.4). */
final class Biff12 {
    private byte[] bytes = new byte[128];
    private int size;

    int size() { return size; }

    private void reserve(int count) {
        if (size + count > bytes.length)
            bytes = Arrays.copyOf(bytes, Math.max(bytes.length * 2, size + count));
    }

    Biff12 u8(int value) {
        reserve(1);
        bytes[size++] = (byte)value;
        return this;
    }

    Biff12 u16(int value) { return u8(value).u8(value >>> 8); }
    Biff12 u32(int value) { return u16(value).u16(value >>> 16); }

    Biff12 real(double value) {
        long bits = Double.doubleToLongBits(value);
        return u32((int)bits).u32((int)(bits >>> 32));
    }

    Biff12 string(String value) {
        u32(value.length());
        reserve(2 * value.length());
        for (int i=0; i<value.length(); i++) {
            char c=value.charAt(i);
            bytes[size++]=(byte)c;
            bytes[size++]=(byte)(c >>> 8);
        }
        return this;
    }

    Biff12 range(int top, int bottom, int left, int right) {
        return u32(top).u32(bottom).u32(left).u32(right);
    }

    private void variable(int value) {
        while (value >= 128) {
            u8(value | 128);
            value >>>= 7;
        }
        u8(value);
    }

    Biff12 header(int type, int length) {
        variable(type);
        variable(length);
        return this;
    }

    void empty(int type) { header(type, 0); }
    void count(int type, int count) { header(type, 4).u32(count); }

    void record(int type, Biff12 body) {
        header(type, body.size);
        take(body);
    }

    // Append a reusable row or record, then recycle its storage.
    void take(Biff12 body) {
        reserve(body.size);
        System.arraycopy(body.bytes, 0, bytes, size, body.size);
        size += body.size;
        body.size = 0;
    }

    byte[] snapshot() { return Arrays.copyOf(bytes, size); }

    void record(int type, byte[] body) {
        header(type, body.length);
        reserve(body.length);
        System.arraycopy(body, 0, bytes, size, body.length);
        size += body.length;
    }

    void flush(OutputStream output) {
        try {
            output.write(bytes, 0, size);
            size = 0;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void validate(String value) {
        for (int i=0; i<value.length(); i++) {
            char c=value.charAt(i);
            if (Character.isHighSurrogate(c) && i+1<value.length() && Character.isLowSurrogate(value.charAt(i+1))) {
                i++;
                continue;
            }
            check((c>=32 || c=='\t' || c=='\n' || c=='\r') && !Character.isSurrogate(c) && c<0xfffe,
                "Invalid character in XLSB string");
        }
    }
}
