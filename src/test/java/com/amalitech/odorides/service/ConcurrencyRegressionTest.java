package com.amalitech.odorides.service;

import com.amalitech.odorides.domain.Settlement;
import com.amalitech.odorides.parser.TripParser;
import com.amalitech.odorides.policy.EarningsPolicy;
import com.amalitech.odorides.source.CountingTripLogSource;
import com.amalitech.odorides.source.DirectoryTripLogSource;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrencyRegressionTest {
    private static final Path DATA = Path.of("data");
    private static final int RUNS_PER_THREAD_COUNT = 25;

    @ParameterizedTest(name = "{0} threads, " + RUNS_PER_THREAD_COUNT + " runs")
    @ValueSource(ints = {1, 4, 16, 32})
    void everyRunMatchesTheExpectedSettlementAndClosesEveryLog(int threads) throws Exception {
        Expected expected = Expected.load(DATA.resolve("EXPECTED.txt"));
        SettlementEngine engine = new SettlementEngine(new TripParser(), new EarningsPolicy(), threads);
        int logsInSampleData = new DirectoryTripLogSource(DATA).logs().size();
        assertTrue(logsInSampleData > 0, "the sample data folder has no logs");

        for (int run = 1; run <= RUNS_PER_THREAD_COUNT; run++) {
            CountingTripLogSource logs = new CountingTripLogSource(new DirectoryTripLogSource(DATA));

            Settlement settlement = engine.settle(logs);

            String where = "run " + run + " on " + threads + " threads: ";
            assertEquals(expected.grandTotal(), settlement.totalPaidToDriversPesewas(), where + "total paid to drivers");
            assertEquals(expected.poolFares(), settlement.poolFaresPesewas(), where + "pool fares collected");
            assertEquals(expected.poolNotes(), settlement.poolTripCount(), where + "pool settlement notes");
            assertEquals(logsInSampleData, logs.readersOpened(), where + "one reader per log");
            assertEquals(logs.readersOpened(), logs.readersClosed(), where + "readers left open");
        }
    }

    private record Expected(long grandTotal, long poolFares, int poolNotes) {
        static Expected load(Path file) throws Exception {
            String[] fields = Files.readString(file).trim().split(",");
            return new Expected(Long.parseLong(fields[0]), Long.parseLong(fields[1]), Integer.parseInt(fields[2]));
        }
    }
}
