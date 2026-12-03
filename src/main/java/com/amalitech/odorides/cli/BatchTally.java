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
    static final String DATA_DIRECTORY_PROPERTY = "odo.data";
    static final String RUN_THREADS_PROPERTY = "odo.threads";

    private static final String DEFAULT_DATA_DIRECTORY = "data";
    private static final int THREADS_USED_BY_THE_ORIGINAL_JOB = 8;
    private static final int DEFAULT_STRESS_RUNS = 200;
    private static final int DEFAULT_STRESS_THREADS = 16;
    private static final int EXIT_SETTLEMENT_FAILED = 1;
    private static final int EXIT_USAGE = 2;

    private static final String USAGE = """
            Usage: java [-Dodo.data=<folder>] [-Dodo.threads=<n>] -jar odo-rides.jar <command>
              run                       settle the day's logs and print the earnings report (default)
              stress [runs] [threads]   settle repeatedly and compare with EXPECTED.txt (default 200 16)
              generate                  rewrite the sample data and its expected answer""";

    private BatchTally() {
    }

    public static void main(String[] args) throws Exception {
        try {
            Path data = Path.of(System.getProperty(DATA_DIRECTORY_PROPERTY, DEFAULT_DATA_DIRECTORY));
            String command = args.length > 0 ? args[0] : "run";
            switch (command) {
                case "run" -> run(data, positiveInt(System.getProperty(RUN_THREADS_PROPERTY),
                        THREADS_USED_BY_THE_ORIGINAL_JOB, RUN_THREADS_PROPERTY));
                case "stress" -> new StressHarness(data).run(
                        positiveInt(argument(args, 1), DEFAULT_STRESS_RUNS, "runs"),
                        positiveInt(argument(args, 2), DEFAULT_STRESS_THREADS, "threads"));
                case "generate" -> SampleDataGenerator.generate(data);
                default -> throw new UsageException("unknown command '" + command + "'");
            }
        } catch (UsageException wrongUsage) {
            System.err.println(wrongUsage.getMessage());
            System.err.println(USAGE);
            System.exit(EXIT_USAGE);
        }
    }

    static SettlementEngine newEngine(int threads) {
        return new SettlementEngine(new TripParser(), new EarningsPolicy(), threads);
    }

    private static void run(Path data, int threads) {
        try {
            Settlement settlement = newEngine(threads).settle(new DirectoryTripLogSource(data));
            new SettlementReport().printTo(settlement, System.out);
        } catch (SettlementFailedException failure) {
            System.err.println("Settlement failed, no totals were produced: " + failure.getMessage());
            System.exit(EXIT_SETTLEMENT_FAILED);
        }
    }

    private static String argument(String[] args, int index) {
        return args.length > index ? args[index] : null;
    }

    static int positiveInt(String text, int defaultValue, String name) throws UsageException {
        if (text == null) {
            return defaultValue;
        }
        String problem = name + " must be a whole number of at least 1, was '" + text + "'";
        int value;
        try {
            value = Integer.parseInt(text.trim());
        } catch (NumberFormatException notANumber) {
            throw new UsageException(problem);
        }
        if (value < 1) {
            throw new UsageException(problem);
        }
        return value;
    }

    static final class UsageException extends Exception {
        UsageException(String message) {
            super(message);
        }
    }
}
