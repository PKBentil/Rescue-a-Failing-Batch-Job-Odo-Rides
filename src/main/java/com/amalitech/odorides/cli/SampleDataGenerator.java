package com.amalitech.odorides.cli;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

final class SampleDataGenerator {
    private static final int FILES = 150;
    private static final int RECORDS_PER_FILE = 60;
    private static final long SEED = 42;

    private SampleDataGenerator() {
    }

    static void generate(Path data) throws IOException {
        Files.createDirectories(data);
        try (DirectoryStream<Path> oldLogs = Files.newDirectoryStream(data, "*.log")) {
            for (Path oldLog : oldLogs) {
                Files.delete(oldLog);
            }
        }
        Random random = new Random(SEED);
        long expectedGrand = 0;
        long expectedPoolFares = 0;
        Set<String> expectedPoolNotes = new HashSet<>();
        for (int i = 0; i < FILES; i++) {
            StringBuilder log = new StringBuilder();
            int hour = i % 15 + 6;
            for (int j = 0; j < RECORDS_PER_FILE; j++) {
                String driver = String.format("DRIVER_%02d", random.nextInt(12) + 1);
                String trip = String.format("T%03d-%02d", i + 1, j + 1);
                long fare = 1500 + random.nextInt(6000);
                if (random.nextInt(14) == 0) {
                    log.append(driver).append(',').append(trip).append(",POOL,").append(fare).append('\n');
                    expectedGrand += fare * 70 / 100;
                    expectedPoolFares += fare;
                    expectedPoolNotes.add("Pool trip " + trip + " for " + driver + ": fare " + fare + ", driver share 70%");
                } else {
                    log.append(driver).append(',').append(trip).append(",STANDARD,").append(fare).append('\n');
                    expectedGrand += fare * 80 / 100;
                }
            }
            Files.writeString(data.resolve(String.format("trips_%03d_h%02d.log", i + 1, hour)), log.toString());
        }
        Files.writeString(data.resolve("EXPECTED.txt"),
                expectedGrand + "," + expectedPoolFares + "," + expectedPoolNotes.size() + "\n");
        System.out.println("Generated " + FILES + " files. Expected: grand total " + expectedGrand
                + ", pool fares " + expectedPoolFares + ", " + expectedPoolNotes.size() + " pool settlement notes.");
    }
}
