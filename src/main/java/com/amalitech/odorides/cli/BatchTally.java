package com.amalitech.odorides.cli;

import com.amalitech.odorides.domain.Settlement;
import com.amalitech.odorides.exception.SettlementFailedException;
import com.amalitech.odorides.parser.TripParser;
import com.amalitech.odorides.policy.EarningsPolicy;
import com.amalitech.odorides.report.SettlementReport;
import com.amalitech.odorides.service.SettlementEngine;
import com.amalitech.odorides.source.DirectoryTripLogSource;

import java.nio.file.Path;

public final class BatchTally {
    static final Path DATA = Path.of("data");

    private static final int RUN_THREADS = 8;
    private static final int DEFAULT_STRESS_RUNS = 200;
    private static final int DEFAULT_STRESS_THREADS = 16;
    private static final int EXIT_SETTLEMENT_FAILED = 1;

    private BatchTally() {
    }

    public static void main(String[] args) throws Exception {
        String command = args.length > 0 ? args[0] : "run";
        switch (command) {
            case "generate" -> SampleDataGenerator.generate(DATA);
            case "stress" -> new StressHarness(DATA).run(
                    intArgument(args, 1, DEFAULT_STRESS_RUNS),
                    intArgument(args, 2, DEFAULT_STRESS_THREADS));
            default -> run();
        }
    }

    static SettlementEngine newEngine(int threads) {
        return new SettlementEngine(new TripParser(), new EarningsPolicy(), threads);
    }

    private static void run() {
        try {
            Settlement settlement = newEngine(RUN_THREADS).settle(new DirectoryTripLogSource(DATA));
            new SettlementReport().printTo(settlement, System.out);
        } catch (SettlementFailedException failure) {
            System.err.println("Settlement failed, no totals were produced: " + failure.getMessage());
            System.exit(EXIT_SETTLEMENT_FAILED);
        }
    }

    private static int intArgument(String[] args, int index, int defaultValue) {
        return args.length > index ? Integer.parseInt(args[index]) : defaultValue;
    }
}
