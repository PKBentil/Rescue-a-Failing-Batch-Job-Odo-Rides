package com.amalitech.odorides.parser;

import com.amalitech.odorides.domain.PoolTrip;
import com.amalitech.odorides.domain.StandardTrip;
import com.amalitech.odorides.exception.InvalidTripRecordException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TripParserTest {
    private final TripParser parser = new TripParser();

    @Test
    void parsesAStandardTrip() throws Exception {
        assertEquals(new StandardTrip("DRIVER_03", "T001-01", 4263), parser.parse("DRIVER_03,T001-01,STANDARD,4263"));
    }

    @Test
    void parsesAPoolTrip() throws Exception {
        assertEquals(new PoolTrip("DRIVER_12", "T001-09", 6741), parser.parse("DRIVER_12,T001-09,POOL,6741"));
    }

    @Test
    void rejectsAnUnknownTripTypeInsteadOfSkippingIt() {
        InvalidTripRecordException rejected = assertThrows(InvalidTripRecordException.class,
                () -> parser.parse("DRIVER_01,T200-01,DELIVERY,2500"));

        assertEquals("unknown trip type 'DELIVERY'", rejected.getMessage());
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource(delimiter = '|', value = {
            "DRIVER_01,T001-01,STANDARD          | expected 4 comma-separated fields but found 3",
            "DRIVER_01,T001-01,STANDARD,100,x    | expected 4 comma-separated fields but found 5",
            "DRIVER_01,T001-01,STANDARD,12.50    | fare is not a whole number of pesewas: '12.50'",
            "DRIVER_01,T001-01,STANDARD,abc      | fare is not a whole number of pesewas: 'abc'",
            "DRIVER_01,T001-01,STANDARD,-100     | fare cannot be negative: -100",
            "' ,T001-01,STANDARD,100'            | driver id is missing",
            "DRIVER_01,,POOL,100                 | trip id is missing",
    })
    void rejectsDamagedLinesWithAReason(String line, String reason) {
        InvalidTripRecordException rejected = assertThrows(InvalidTripRecordException.class, () -> parser.parse(line));

        assertEquals(reason, rejected.getMessage());
    }
}
