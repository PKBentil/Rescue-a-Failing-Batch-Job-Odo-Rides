import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Locks in the settlement report exactly as finance receives it.
 *
 * <p>The golden file was captured from the corrected job and checked line by line against an
 * independent recomputation of the sample data. Any change to a driver's earnings, the ordering
 * or the wording fails this test, so later refactoring cannot silently change what drivers are
 * paid or how it is reported.
 */
class SettlementReportGoldenTest {

    private static final Path GOLDEN = Path.of("src/test/resources/golden/run-output.txt");

    @Test
    void reportMatchesTheApprovedOutputExactly() throws Exception {
        String expected = Files.readString(GOLDEN, StandardCharsets.UTF_8);

        String actual = captureStandardOut(() -> new BatchTally().runOnce());

        assertEquals(normaliseLineEndings(expected), normaliseLineEndings(actual));
    }

    private static String captureStandardOut(ThrowingAction action) throws Exception {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            action.run();
        } finally {
            System.setOut(original);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    /** Windows prints CRLF and the golden file is stored with LF; the content is what matters. */
    private static String normaliseLineEndings(String text) {
        return text.replace("\r\n", "\n");
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }
}
