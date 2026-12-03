package com.amalitech.odorides.cli;

import com.amalitech.odorides.domain.Settlement;
import com.amalitech.odorides.exception.SettlementFailedException;
import com.amalitech.odorides.service.SettlementEngine;
import com.amalitech.odorides.source.CountingTripLogSource;
import com.amalitech.odorides.source.DirectoryTripLogSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class StressHarness {
    private static final int MAX_RUNS_SHOWN = 10;

    private final Path dataDirectory;

    StressHarness(Path dataDirectory) {
        this.dataDirectory = dataDirectory;
    }

    void run(int runs, int threads) throws IOException {
        Expected expected = Expected.load(dataDirectory.resolve("EXPECTED.txt"));
        CountingTripLogSource logs = new CountingTripLogSource(new DirectoryTripLogSource(dataDirectory));
        SettlementEngine engine = BatchTally.newEngine(threads);

        int wrong = 0;
        int crashedRuns = 0;
        int shown = 0;
        for (int run = 0; run < runs; run++) {
            try {
                Settlement settlement = engine.settle(logs);
                if (!expected.matches(settlement)) {
                    wrong++;
                    if (shown++ < MAX_RUNS_SHOWN) {
                        System.out.println("run " + run + ": " + expected.describeDifference(settlement));
                    }
                }
            } catch (SettlementFailedException failure) {
                wrong++;
                crashedRuns++;
                if (shown++ < MAX_RUNS_SHOWN) {
                    System.out.println("run " + run + ": settlement failed, a worker thread crashed: "
                            + failure.getMessage());
                }
            }
        }

        System.out.println("--- " + runs + " runs on " + threads + " threads: " + wrong + " wrong, "
                + crashedRuns + " with a crashed worker, " + (runs - wrong) + " correct");
        System.out.println("--- log readers opened: " + logs.readersOpened() + ", closed: " + logs.readersClosed());
    }

    private record Expected(long grandTotal, long poolFares, int poolNotes) {
        static Expected load(Path file) throws IOException {
            String[] fields = Files.readString(file).trim().split(",");
            return new Expected(Long.parseLong(fields[0]), Long.parseLong(fields[1]), Integer.parseInt(fields[2]));
        }

        boolean matches(Settlement settlement) {
            return settlement.totalPaidToDriversPesewas() == grandTotal
                    && settlement.poolFaresPesewas() == poolFares
                    && settlement.poolTripCount() == poolNotes;
        }

        String describeDifference(Settlement settlement) {
            return "grand " + settlement.totalPaidToDriversPesewas() + " (expected " + grandTotal + "), pool fares "
                    + settlement.poolFaresPesewas() + " (expected " + poolFares + "), pool settlement notes "
                    + settlement.poolTripCount() + " (expected " + poolNotes + ")";
        }
    }
}
