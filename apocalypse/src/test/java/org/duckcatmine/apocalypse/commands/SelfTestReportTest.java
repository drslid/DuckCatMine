package org.duckcatmine.apocalypse.commands;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class SelfTestReportTest {
    @Test void successfulChecksCollapseAndSkippedSectionsStayVisible() {
        var lines = new ArrayList<>(Collections.nCopies(250, "OK  jeu : " + "x".repeat(80)));
        lines.add("--  monde : ignoré, aucun monde associé");
        String summary = SelfTest.remoteSummary(lines);
        assertTrue(summary.startsWith("Autotest réussi. 250 OK"));
        assertTrue(summary.contains("aucun monde associé"));
        assertTrue(summary.getBytes(StandardCharsets.UTF_8).length < 256);
    }

    @Test void diagnosticsAreBoundedInUtf8AndPreserveTheFailureSignal() {
        var lines = new ArrayList<>(List.of("OK  monde", "ÉCHEC parcours : " + "界".repeat(8192), "ÉCHEC carnet : vide"));
        lines.addAll(Collections.nCopies(48, "ÉCHEC exception : " + "📻".repeat(500)));
        String summary = SelfTest.remoteSummary(lines);
        assertTrue(summary.startsWith("Autotest en échec. 1 OK, 50 en échec."));
        assertTrue(summary.contains("ÉCHEC parcours"));
        assertTrue(summary.contains("ÉCHEC carnet : vide"));
        assertTrue(summary.getBytes(StandardCharsets.UTF_8).length < 3000);
    }
}
