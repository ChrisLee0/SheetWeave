package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.*;
import static io.github.chrislee0.sheetweave.OfficePassword.*;

/** MS-OFFCRYPTO 2.3.4. AES-256-CBC segments, password key wrapping and HMAC-SHA512. */
final class AgileEncryption {
    private static final String PASSWORD_NS="http://schemas.microsoft.com/office/2006/keyEncryptor/password";
    private static final String PARAMS=" saltSize='16' blockSize='16' keyBits='256' hashSize='64'"
        +" cipherAlgorithm='AES' cipherChaining='ChainingModeCBC' hashAlgorithm='SHA512'";
    private final byte[] key=random(32), salt=random(16), macKey=random(64);
    private final byte[] segment=new byte[4096];
    private final Cipher aes;
    private long size;
    private int index, used;

    private AgileEncryption() throws GeneralSecurityException {
        aes=Cipher.getInstance("AES/CBC/NoPadding");
        if (Cipher.getMaxAllowedKeyLength("AES")<256)
            throw new InvalidKeyException("This JRE does not enable AES-256");
    }

    static void write(OutputStream out, String password, ExcelFormat format, Path directory,
                      boolean memory, TempWorkbook.Generator source) throws IOException {
        validate(password);
        try {
            AgileEncryption encryption=new AgileEncryption();
            try {
                if (memory) {
                    ByteArrayOutputStream data=new ByteArrayOutputStream();
                    encryption.encrypt(source,data);
                    encryption.finish(out,password,data::writeTo);
                } else {
                    try (TempWorkbook data=TempWorkbook.generate(directory,format,
                            sink -> encryption.encrypt(source,sink))) {
                        encryption.finish(out,password,data::writeTo);
                    }
                }
            } finally {
                Arrays.fill(encryption.key,(byte)0);
                Arrays.fill(encryption.macKey,(byte)0);
                Arrays.fill(encryption.segment,(byte)0);
            }
        } catch (GeneralSecurityException e) {
            throw new IOException("Office encryption failed",e);
        }
    }

    private static byte[] digest(byte[] prefix, byte[] suffix, int length) {
        MessageDigest md=sha512();
        md.update(prefix);
        return Arrays.copyOf(md.digest(suffix),length);
    }

    private byte[] encrypt(byte[] secret, byte[] iv, byte[] data, int length) throws GeneralSecurityException {
        aes.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(secret,"AES"),new IvParameterSpec(iv));
        return aes.doFinal(data,0,length);
    }

    private void flushSegment(OutputStream sink) throws IOException {
        if (used==0) return;
        int padded=(used+15)&~15;
        Arrays.fill(segment,used,padded,(byte)0);
        byte[] number=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(index++).array();
        try { sink.write(encrypt(key,digest(salt,number,16),segment,padded)); }
        catch (GeneralSecurityException e) { throw new IOException("Cannot encrypt package segment",e); }
        size+=used;
        used=0;
    }

    private void encrypt(TempWorkbook.Generator source, OutputStream sink) throws IOException {
        source.generate(new OutputStream() {
            @Override public void write(int value) throws IOException {
                segment[used++]=(byte)value;
                if (used==segment.length) flushSegment(sink);
            }
            @Override public void write(byte[] bytes,int offset,int length) throws IOException {
                while (length>0) {
                    int n=Math.min(segment.length-used,length);
                    System.arraycopy(bytes,offset,segment,used,n);
                    offset+=n;
                    length-=n;
                    used+=n;
                    if (used==segment.length) flushSegment(sink);
                }
            }
        });
        flushSegment(sink);
    }

    // Fixed eight-byte block keys in wire order, MS-OFFCRYPTO 2.3.4.13-14.
    private static byte[] block(long value) { return ByteBuffer.allocate(8).putLong(value).array(); }

    private String wrap(OfficePassword p, long purpose, byte[] data) throws GeneralSecurityException {
        byte[] derived=digest(p.hash,block(purpose),32);
        try { return base64(encrypt(derived,p.salt,data,data.length)); }
        finally { Arrays.fill(derived,(byte)0); }
    }

    private String seal(long purpose, byte[] data) throws GeneralSecurityException {
        return base64(encrypt(key,digest(salt,block(purpose),16),data,data.length));
    }

    private byte[] info(String password, byte[] tag) throws GeneralSecurityException {
        OfficePassword p=new OfficePassword(password,true);
        byte[] verifier=random(16);
        try {
            String xml="<?xml version='1.0' encoding='UTF-8' standalone='yes'?>"
                +"<encryption xmlns='http://schemas.microsoft.com/office/2006/encryption' xmlns:p='"+PASSWORD_NS+"'>"
                +"<keyData"+PARAMS+" saltValue='"+base64(salt)+"'/>"
                +"<dataIntegrity encryptedHmacKey='"+seal(0x5fb2ad010cb9e1f6L,macKey)
                +"' encryptedHmacValue='"+seal(0xa0677f02b22c8433L,tag)+"'/>"
                +"<keyEncryptors><keyEncryptor uri='"+PASSWORD_NS+"'><p:encryptedKey"+PARAMS
                +" spinCount='"+SPINS+"' saltValue='"+base64(p.salt)
                +"' encryptedVerifierHashInput='"+wrap(p,0xfea7d2763b4b9e79L,verifier)
                +"' encryptedVerifierHashValue='"+wrap(p,0xd7aa0f6d3061344eL,sha512().digest(verifier))
                +"' encryptedKeyValue='"+wrap(p,0x146e0be7abacd0d6L,key)
                +"'/></keyEncryptor></keyEncryptors></encryption>";
            byte[] bytes=xml.getBytes(StandardCharsets.UTF_8);
            return ByteBuffer.allocate(8+bytes.length).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x00040004).putInt(0x40).put(bytes).array();
        } finally { Arrays.fill(p.hash,(byte)0); }
    }

    private void finish(OutputStream out,String password,TempWorkbook.Generator ciphertext)
            throws IOException,GeneralSecurityException {
        byte[] prefix=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(size).array();
        TempWorkbook.Generator payload=target -> { target.write(prefix); ciphertext.generate(target); };
        Mac mac=Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec(macKey,"HmacSHA512"));
        payload.generate(new OutputStream() {
            @Override public void write(int value) { mac.update((byte)value); }
            @Override public void write(byte[] b,int off,int n) { mac.update(b,off,n); }
        });
        new EncryptedContainer(info(password,mac.doFinal()),8+((size+15)&~15L),payload).write(out);
    }
}
