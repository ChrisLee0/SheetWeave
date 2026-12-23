package io.github.chrislee0.sheetweave;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** MS-OFFCRYPTO uses different iteration orders for file encryption and sheet protection. */
final class OfficePassword {
    static final int SPINS = 100000;
    private static final SecureRandom RNG = new SecureRandom();
    final byte[] salt = random(16);
    final byte[] hash;

    static byte[] random(int length) {
        byte[] bytes = new byte[length];
        RNG.nextBytes(bytes);
        return bytes;
    }

    static String base64(byte[] bytes) { return Base64.getEncoder().encodeToString(bytes); }

    static MessageDigest sha512() {
        try { return MessageDigest.getInstance("SHA-512"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    static void validate(String password) {
        SheetWeaveException.check(password != null && !password.isEmpty() && password.length() <= 255
            && StandardCharsets.UTF_16LE.newEncoder().canEncode(password), "Expected a password of 1 to 255 UTF-16 units");
    }

    OfficePassword(String password, boolean file) {
        validate(password);
        MessageDigest md = sha512();
        md.update(salt);
        byte[] input = password.getBytes(StandardCharsets.UTF_16LE);
        hash = md.digest(input);
        Arrays.fill(input, (byte)0);
        byte[] counter = new byte[4];
        for (int i=0; i<SPINS; i++) {
            for (int j=0; j<4; j++) counter[j]=(byte)(i >>> (8*j));
            md.update(file ? counter : hash);
            md.update(file ? hash : counter);
            try { md.digest(hash,0,hash.length); }
            catch (DigestException e) { throw new IllegalStateException(e); }
        }
    }
}
