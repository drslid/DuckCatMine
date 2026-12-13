package org.duckcatmine.apocalypse.commands;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RadioLinksTest {
    @TempDir Path temp;

    private String digest(String code) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.US_ASCII)));
    }

    @Test void linksArePrivateSingleUseAndRevocableAcrossRestarts() throws Exception {
        var links = new RadioLinks(temp);
        var alex = UUID.randomUUID();
        var sam = UUID.randomUUID();
        String first = links.issue(alex, 0);
        assertTrue(first.matches("[a-f0-9]{16}"));
        String samCode = links.issue(sam, 1);
        String current = links.issue(alex, 2);
        assertNull(links.redeem(digest(first), 3));
        assertNull(links.redeem(current, 3));
        var grant = links.redeem(digest(current), 4);
        assertEquals(alex, grant.player());
        assertNull(links.redeem(digest(current), 5));
        assertEquals(grant.generation().toString(), Files.readString(temp.resolve(alex.toString())));
        assertEquals(grant, links.redeem(digest(links.issue(alex, 6)), 7));
        assertEquals(sam, links.redeem(digest(samCode), 8).player());
        var another = new RadioLinks(temp);
        another.revoke(alex);
        assertFalse(Files.exists(temp.resolve(alex.toString())));
        assertTrue(Files.exists(temp.resolve(sam.toString())));
        assertNotEquals(grant, another.redeem(digest(another.issue(alex, 9)), 10));
    }

    @Test void pendingInvitationsExpireOrCanBeCancelled() throws Exception {
        var links = new RadioLinks(temp);
        var id = UUID.randomUUID();
        String expired = links.issue(id, 1);
        assertNull(links.redeem(digest(expired), 600_001));
        String cancelled = links.issue(id, 700_000);
        links.revoke(id);
        assertNull(links.redeem(digest(cancelled), 700_001));
    }

    private String announcement(String text) {
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
        return ApocalypseCommand.decodeRadio(token, true);
    }

    @Test void broadcastLimitsAreUnicodeCodePointsAndMessagesRemainLiteral() {
        assertEquals("📻".repeat(180), announcement("📻".repeat(180)));
        assertNull(announcement("📻".repeat(181)));
        assertEquals("À l’abri @a", announcement("À l’abri @a"));
        assertNull(announcement("ordre\nstop"));
        assertNull(announcement("§4"));
        assertNull(announcement("ABC\u202e"));
    }
}
