package org.duckcatmine.apocalypse.commands;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

/** Main-thread pairing. Codes exist only in the player's chat. A marker lets the read-only panel check revocation offline. */
final class RadioLinks {
    private static final long TEN_MINUTES = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();
    private record Invitation(UUID player, long until) {}
    record Grant(UUID player, UUID generation) {}

    private final Map<String, Invitation> invitations = new HashMap<>();
    private final Path folder;

    RadioLinks(Path folder) {
        this.folder = folder;
    }

    private static String hash(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    String issue(UUID player, long now) {
        invitations.values().removeIf(item -> item.until <= now || item.player.equals(player));
        String code = HexFormat.of().toHexDigits(RANDOM.nextLong());
        invitations.put(hash(code), new Invitation(player, now + TEN_MINUTES));
        return code;
    }

    Grant redeem(String digest, long now) throws IOException {
        Invitation item = invitations.remove(digest);
        if (item == null || item.until <= now) return null;
        Path file = folder.resolve(item.player.toString());
        if (!Files.exists(file)) {
            Files.createDirectories(folder);
            Files.writeString(file, UUID.randomUUID().toString(), StandardOpenOption.CREATE_NEW);
        }
        try {
            return new Grant(item.player, UUID.fromString(Files.readString(file)));
        } catch (IllegalArgumentException corrupt) {
            throw new IOException("Autorisation radio illisible", corrupt);
        }
    }

    void revoke(UUID player) throws IOException {
        invitations.values().removeIf(item -> item.player.equals(player));
        Files.deleteIfExists(folder.resolve(player.toString()));
    }
}
