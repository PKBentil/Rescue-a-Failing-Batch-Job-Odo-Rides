import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Guards against the file-handle leak (DIAGNOSIS.md #6) coming back.
 *
 * <p>Every log reader the job opens must be closed again. The counters are shared by the whole
 * JVM, so the test compares how much they moved during this one settlement.
 */
class ResourceLeakTest {

    private static final int LOG_FILES_IN_SAMPLE_DATA = 150;

    @Test
    void everyLogReaderOpenedIsClosed() throws Exception {
        int openedBefore = BatchTally.READERS_OPENED.get();
        int closedBefore = BatchTally.READERS_CLOSED.get();

        new BatchTally().tally(16);

        int opened = BatchTally.READERS_OPENED.get() - openedBefore;
        int closed = BatchTally.READERS_CLOSED.get() - closedBefore;
        assertEquals(LOG_FILES_IN_SAMPLE_DATA, opened, "one reader per log file");
        assertEquals(opened, closed, "readers left open");
    }
}
