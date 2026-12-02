import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Guards against the lost-update and crash defects (DIAGNOSIS.md #1-#5) coming back.
 *
 * <p>Race conditions are intermittent, so a single run proves little. Each thread count is run
 * many times and every run must match the known correct answer in data/EXPECTED.txt. Before the
 * fix, every 16-thread run failed this check.
 */
class ConcurrencyRegressionTest {

    private static final int RUNS_PER_THREAD_COUNT = 25;

    @ParameterizedTest(name = "{0} threads, " + RUNS_PER_THREAD_COUNT + " runs")
    @ValueSource(ints = {1, 4, 16, 32})
    void everyRunMatchesTheExpectedSettlement(int threads) throws Exception {
        Expected expected = Expected.load();

        for (int run = 1; run <= RUNS_PER_THREAD_COUNT; run++) {
            BatchTally job = new BatchTally();
            long grandTotal = job.tally(threads);

            String where = "run " + run + " on " + threads + " threads: ";
            assertEquals(expected.grandTotal(), grandTotal, where + "total paid to drivers");
            assertEquals(expected.poolFares(), job.poolFares, where + "pool fares collected");
            assertEquals(expected.poolNotes(), job.warnings.size(), where + "pool settlement notes");
        }
    }

    /** The independently generated correct answer for the sample data. */
    private record Expected(long grandTotal, long poolFares, int poolNotes) {
        static Expected load() throws Exception {
            String[] fields = Files.readString(Path.of("data/EXPECTED.txt")).trim().split(",");
            return new Expected(Long.parseLong(fields[0]), Long.parseLong(fields[1]), Integer.parseInt(fields[2]));
        }
    }
}
