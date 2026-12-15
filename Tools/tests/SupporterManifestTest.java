package com.exteragram.messenger.badges;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;
import java.util.Arrays;

public final class SupporterManifestTest {
    private static final long NOW = 1797310000L;
    private static int passed;
    private static KeyPair key;
    private interface Check { void run() throws Exception; }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        passed++;
    }

    private static void reject(Check operation, String message) throws Exception {
        try {
            operation.run();
        } catch (IOException | GeneralSecurityException expected) {
            passed++;
            return;
        }
        throw new AssertionError(message);
    }

    private static byte[] sign(String text, PrivateKey privateKey) throws Exception {
        byte[] payload = text.getBytes(StandardCharsets.US_ASCII);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(privateKey);
        signer.update(payload);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(payload.length);
        out.write(payload);
        out.write(signer.sign());
        return bytes.toByteArray();
    }

    private static byte[] envelope(long revision, long issued, long expires, String rows) throws Exception {
        return sign("LGSR1\n" + revision + "\n" + issued + "\n" + expires + "\n" + rows, key.getPrivate());
    }

    public static void main(String[] args) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        key = generator.generateKeyPair();
        PublicKey publicKey = SupporterManifest.decodeKey(key.getPublic().getEncoded());
        byte[] first = envelope(1, NOW - 100, NOW + 1000, "123,SUPPORTER,1,456\n456,DEVELOPER,0,789\n");
        SupporterManifest old = SupporterManifest.verify(first, publicKey, NOW);
        check(old.revision == 1 && old.size() == 2, "valid signed registry");
        check(old.get(123, NOW).number == 1 && old.get(123, NOW).documentId == 456, "entry details");
        check(old.get(456, NOW).role == SupporterManifest.Role.DEVELOPER, "display role");
        check(old.get(999, NOW) == null, "unknown user");
        check(old.get(123, NOW + 1000) == null, "expires at boundary");
        byte[] changed = first.clone();
        changed[10] ^= 1;
        reject(() -> SupporterManifest.verify(changed, publicKey, NOW), "tampered payload");
        byte[] badSignature = first.clone();
        badSignature[badSignature.length - 1] ^= 1;
        reject(() -> SupporterManifest.verify(badSignature, publicKey, NOW), "tampered signature");
        PublicKey other = generator.generateKeyPair().getPublic();
        reject(() -> SupporterManifest.verify(first, other, NOW), "wrong key");
        reject(() -> SupporterManifest.verify(Arrays.copyOf(first, first.length - 1), publicKey, NOW), "truncation");
        reject(() -> SupporterManifest.verify(Arrays.copyOf(first, first.length + 1), publicKey, NOW), "trailing bytes");
        reject(() -> SupporterManifest.verify(new byte[SupporterManifest.MAX_BYTES + 1], publicKey, NOW), "oversized envelope");
        reject(() -> SupporterManifest.verify(envelope(2, NOW - 10, NOW + 100, "123,SUPPORTER,1,456\n123,FOUNDING,2,457\n"), publicKey, NOW), "duplicate ID");
        reject(() -> SupporterManifest.verify(envelope(2, NOW - 10, NOW + 100, "123,SUPPORTER,1,456\n124,FOUNDING,1,457\n"), publicKey, NOW), "duplicate number");
        reject(() -> SupporterManifest.verify(envelope(2, NOW - 10, NOW + 100, "123,DEVELOPER,1,456\n"), publicKey, NOW), "developer number");
        reject(() -> SupporterManifest.verify(envelope(2, NOW - 10, NOW + 100, "123,ADMIN,0,456\n"), publicKey, NOW), "invalid role");
        reject(() -> SupporterManifest.verify(envelope(2, NOW - 10, NOW + 100, "0123,SUPPORTER,0,456\n"), publicKey, NOW), "noncanonical ID");
        reject(() -> SupporterManifest.verify(envelope(2, NOW - 10, NOW + 100, "123,SUPPORTER,0,0\n"), publicKey, NOW), "zero emoji ID");
        reject(() -> SupporterManifest.verify(envelope(2, NOW + 301, NOW + 1000, ""), publicKey, NOW), "future issued");
        reject(() -> SupporterManifest.verify(envelope(2, NOW, NOW + 91L * 86400, ""), publicKey, NOW), "long expiry");
        reject(() -> SupporterManifest.verify(envelope(2, NOW, NOW, ""), publicKey, NOW), "invalid expiry");
        byte[] second = envelope(2, NOW - 1, NOW + 100, "");
        SupporterManifest newer = SupporterManifest.verify(second, publicKey, NOW);
        check(newer.size() == 0 && SupporterManifest.canReplace(old, first, newer, second, NOW), "empty revocation");
        check(!SupporterManifest.canReplace(newer, second, old, first, NOW), "rollback");
        check(SupporterManifest.canReplace(old, first, old, first, NOW), "identical refresh");
        byte[] collision = envelope(1, NOW - 1, NOW + 100, "");
        check(!SupporterManifest.canReplace(old, first, SupporterManifest.verify(collision, publicKey, NOW), collision, NOW), "same revision changed payload");
        byte[] expired = envelope(3, NOW - 100, NOW - 1, "123,SUPPORTER,1,456\n");
        SupporterManifest expiredManifest = SupporterManifest.verify(expired, publicKey, NOW);
        check(!expiredManifest.isCurrent(NOW) && expiredManifest.get(123, NOW) == null, "expired cache floor only");
        check(!SupporterManifest.canReplace(newer, second, expiredManifest, expired, NOW), "reject expired refresh");
        check(!SupporterManifest.canReplace(expiredManifest, expired, newer, second, NOW), "expired cache still prevents rollback");
        reject(() -> SupporterManifest.readBounded(new ByteArrayInputStream(new byte[1025]), 1024), "bounded reader");
        check(SupporterManifest.readBounded(new ByteArrayInputStream(new byte[1024]), 1024).length == 1024, "exact boundary");
        if (args.length == 2) {
            PublicKey cliKey = SupporterManifest.decodeKey(Files.readAllBytes(Path.of(args[0])));
            long now = System.currentTimeMillis() / 1000L;
            SupporterManifest cli = SupporterManifest.verify(Files.readAllBytes(Path.of(args[1])), cliKey, now);
            check(cli.revision == 7 && cli.size() == 1 && cli.get(123, now).number == 4, "Python/OpenSSL signer interoperability");
        }
        System.out.println("SupporterManifest checks passed: " + passed);
    }
}
