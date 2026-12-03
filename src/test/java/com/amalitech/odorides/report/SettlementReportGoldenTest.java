package com.amalitech.odorides.report;

import com.amalitech.odorides.domain.Settlement;
import com.amalitech.odorides.parser.TripParser;
import com.amalitech.odorides.policy.EarningsPolicy;
import com.amalitech.odorides.service.SettlementEngine;
import com.amalitech.odorides.source.DirectoryTripLogSource;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettlementReportGoldenTest {
    private static final Path GOLDEN = Path.of("src/test/resources/golden/run-output.txt");
    private static final Path DATA = Path.of("data");

    @Test
    void reportMatchesTheApprovedOutputExactly() throws Exception {
        Settlement settlement = new SettlementEngine(new TripParser(), new EarningsPolicy(), 8)
                .settle(new DirectoryTripLogSource(DATA));

        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        try (PrintStream out = new PrintStream(printed, true, StandardCharsets.UTF_8)) {
            new SettlementReport().printTo(settlement, out);
        }

        String expected = Files.readString(GOLDEN, StandardCharsets.UTF_8);
        assertEquals(withUnixLineEndings(expected), withUnixLineEndings(printed.toString(StandardCharsets.UTF_8)));
    }

    private static String withUnixLineEndings(String text) {
        return text.replace("\r\n", "\n");
    }
}
