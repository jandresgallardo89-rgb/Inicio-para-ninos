package app.miinicio.launcher;

import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** PBKDF2 hashing so the PIN is never stored in plain text. */
final class PinHash {
    static final String SHA256 = "PBKDF2WithHmacSHA256";
    /** Android 7.x has no PBKDF2 with SHA-256; SHA-1 is still a sound PBKDF2 PRF. */
    static final String SHA1 = "PBKDF2WithHmacSHA1";
    private static final int ITERATIONS = 12_000;

    private PinHash() {
    }

    static byte[] newSalt() {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return salt;
    }

    /** The strongest variant this phone supports. */
    static String bestAlgorithm() {
        try {
            SecretKeyFactory.getInstance(SHA256);
            return SHA256;
        } catch (GeneralSecurityException e) {
            return SHA1;
        }
    }

    static String hash(String pin, byte[] salt, String algorithm) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256);
            SecretKeyFactory f = SecretKeyFactory.getInstance(algorithm);
            byte[] out = f.generateSecret(spec).getEncoded();
            spec.clearPassword();
            return Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean equal(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
