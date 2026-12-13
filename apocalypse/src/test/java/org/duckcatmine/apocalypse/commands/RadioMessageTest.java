package org.duckcatmine.apocalypse.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

class RadioMessageTest {
    private static String token(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test void privateDispatchPreservesAccentsAndLiteralTextUpToThePanelLimit() {
        for (String message : List.of("À l’abri près du café !", "📻 Reçu, @a /message", "東".repeat(160)))
            assertEquals(message, ApocalypseCommand.radioMessage(token(message)));
        assertEquals("Reviens", ApocalypseCommand.radioMessage(token("  Reviens ")));
    }

    @Test void invalidTokensOrMessagesAreRefusedEvenWhenSentDirectlyToPaper() {
        for (String value : List.of("", "x", "abc=", "_w", "a b", "a\n", "a".repeat(641)))
            assertNull(ApocalypseCommand.radioMessage(value));
        for (String value : List.of("  ", " ", "a".repeat(161), "x\r", "x\n", "x\t", "x\0", "§e", "A\u202e", "A\u2028", "A\u2029"))
            assertNull(ApocalypseCommand.radioMessage(token(value)));
    }
}
