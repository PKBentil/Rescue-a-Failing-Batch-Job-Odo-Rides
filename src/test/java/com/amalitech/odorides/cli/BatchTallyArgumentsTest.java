package com.amalitech.odorides.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BatchTallyArgumentsTest {
    @Test
    void aMissingNumberUsesTheDefault() throws Exception {
        assertEquals(200, BatchTally.positiveInt(null, 200, "runs"));
    }

    @Test
    void aValidNumberIsUsed() throws Exception {
        assertEquals(32, BatchTally.positiveInt("32", 16, "threads"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-4", "1.5", ""})
    void anInvalidNumberIsAUsageErrorNotAStackTrace(String text) {
        BatchTally.UsageException failure = assertThrows(BatchTally.UsageException.class,
                () -> BatchTally.positiveInt(text, 16, "threads"));

        assertEquals("threads must be a whole number of at least 1, was '" + text + "'", failure.getMessage());
    }
}
