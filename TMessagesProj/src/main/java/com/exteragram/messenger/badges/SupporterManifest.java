package com.exteragram.messenger.badges;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Signed, bounded, display-only registry. No Android or network dependency. */
public final class SupporterManifest {
    public static final int MAX_BYTES = 256 * 1024;
    public static final int MAX_KEY_BYTES = 4096;
    private static final int MAX_ENTRIES = 4000;
    private static final long MAX_LIFETIME = 90L * 24 * 60 * 60;
    private static final long CLOCK_SKEW = 300;

    public enum Role { SUPPORTER, FOUNDING, CONTRIBUTOR, DEVELOPER }

    public static final class Entry {
        public final Role role;
        public final int number;
        public final long documentId;
        Entry(Role role, int number, long documentId) {
            this.role = role;
            this.number = number;
            this.documentId = documentId;
        }
    }

    public final long revision;
    public final long issuedAt;
    public final long expiresAt;
    private final Map<Long, Entry> entries;

    private SupporterManifest(long revision, long issuedAt, long expiresAt, Map<Long, Entry> entries) {
        this.revision = revision;
        this.issuedAt = issuedAt;
        this.expiresAt = expiresAt;
        this.entries = Collections.unmodifiableMap(entries);
    }

    public Entry get(long userId, long now) {
        return isCurrent(now) ? entries.get(userId) : null;
    }

    public boolean isCurrent(long now) {
        return now >= issuedAt - CLOCK_SKEW && now < expiresAt;
    }

    public int size() { return entries.size(); }

    public static byte[] readBounded(InputStream in, int limit) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (n == 0) continue;
            if (n > limit - out.size()) throw new IOException("Input exceeds limit");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    public static PublicKey decodeKey(byte[] der) throws GeneralSecurityException {
        if (der == null || der.length == 0 || der.length > MAX_KEY_BYTES) throw new GeneralSecurityException("Invalid key");
        PublicKey key = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        int bits = ((RSAPublicKey) key).getModulus().bitLength();
        if (bits < 2048 || bits > 4096) throw new GeneralSecurityException("Unsupported key size");
        return key;
    }

    /**
     * The envelope is a big-endian uint32 payload length, exact ASCII payload,
     * then a SHA256withRSA signature of those payload bytes. No unsigned metadata is used.
     * Expired signed records may be parsed only to retain the local revision floor.
     */
    public static SupporterManifest verify(byte[] envelope, PublicKey key, long now)
            throws IOException, GeneralSecurityException {
        if (envelope == null || envelope.length > MAX_BYTES || envelope.length < 5
                || !(key instanceof RSAPublicKey)) throw new IOException("Invalid envelope");
        int bits = ((RSAPublicKey) key).getModulus().bitLength();
        if (bits < 2048 || bits > 4096) throw new GeneralSecurityException("Unsupported key size");
        int signatureLength = (bits + 7) / 8;
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(envelope));
        int length = in.readInt();
        if (length <= 0 || length != envelope.length - 4 - signatureLength) throw new IOException("Invalid length");
        byte[] payload = new byte[length];
        byte[] signature = new byte[signatureLength];
        in.readFully(payload);
        in.readFully(signature);
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(key);
        verifier.update(payload);
        if (!verifier.verify(signature)) throw new GeneralSecurityException("Invalid signature");
        for (byte b : payload) {
            if (b != 10 && (b < 32 || b > 126)) throw new IOException("Invalid encoding");
        }
        String[] lines = new String(payload, StandardCharsets.US_ASCII).split("\\n", -1);
        if (lines.length < 5 || lines.length > MAX_ENTRIES + 5 || !"LGSR1".equals(lines[0])
                || !lines[lines.length - 1].isEmpty()) throw new IOException("Invalid format");
        try {
            long revision = positive(lines[1]);
            long issued = positive(lines[2]);
            long expires = positive(lines[3]);
            if (issued > now + CLOCK_SKEW || expires <= issued || expires - issued > MAX_LIFETIME) {
                throw new IOException("Invalid validity period");
            }
            Map<Long, Entry> entries = new HashMap<>();
            Set<Integer> numbers = new HashSet<>();
            for (int i = 4; i < lines.length - 1; i++) {
                String[] fields = lines[i].split(",", -1);
                if (fields.length != 4) throw new IOException("Invalid entry");
                long id = positive(fields[0]);
                Role role = Role.valueOf(fields[1]);
                long n = "0".equals(fields[2]) ? 0 : positive(fields[2]);
                if (n > Integer.MAX_VALUE || n != 0 && role != Role.SUPPORTER && role != Role.FOUNDING
                        || n != 0 && !numbers.add((int) n)) throw new IOException("Invalid supporter number");
                long doc = positive(fields[3]);
                if (entries.put(id, new Entry(role, (int) n, doc)) != null) throw new IOException("Duplicate user");
            }
            return new SupporterManifest(revision, issued, expires, entries);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid signed payload", e);
        }
    }

    public static boolean canReplace(SupporterManifest old, byte[] oldEnvelope,
                                     SupporterManifest next, byte[] nextEnvelope, long now) {
        return next.isCurrent(now) && (old == null || next.revision > old.revision
                || next.revision == old.revision && Arrays.equals(oldEnvelope, nextEnvelope));
    }

    private static long positive(String value) throws IOException {
        if (value.isEmpty() || value.length() > 19 || value.charAt(0) == '0') throw new IOException("Invalid integer");
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) < '0' || value.charAt(i) > '9') throw new IOException("Invalid integer");
        }
        long n = Long.parseLong(value);
        if (n <= 0) throw new IOException("Invalid integer");
        return n;
    }
}
