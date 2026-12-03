package com.amalitech.odorides.service;

import com.amalitech.odorides.exception.DuplicateTripException;
import com.amalitech.odorides.exception.SettlementFailedException;
import com.amalitech.odorides.parser.TripParser;
import com.amalitech.odorides.policy.EarningsPolicy;
import com.amalitech.odorides.source.CountingTripLogSource;
import com.amalitech.odorides.testsupport.InMemoryTripLogSource;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DuplicateTripGuardTest {
    private final SettlementEngine engine = new SettlementEngine(new TripParser(), new EarningsPolicy(), 4);

    @Test
    void aTripInTwoLogsFailsTheSettlementAndNamesBothPlaces() {
        InMemoryTripLogSource logs = new InMemoryTripLogSource()
                .log("trips_041.log", "DRIVER_01,T1,STANDARD,1000", "DRIVER_03,T7,POOL,2500")
                .log("trips_042.log", "DRIVER_02,T2,STANDARD,1000", "DRIVER_03,T7,POOL,2500");

        DuplicateTripException failure = assertThrows(DuplicateTripException.class, () -> engine.settle(logs));

        assertEquals("T7", failure.tripId());
        assertEquals("trip T7 appears more than once, at trips_041.log line 2 and at trips_042.log line 2;"
                + " it would be paid twice", failure.getMessage());
    }

    @Test
    void aTripRepeatedInTheSameLogFailsTheSettlement() {
        InMemoryTripLogSource logs = new InMemoryTripLogSource()
                .log("trips_041.log", "DRIVER_01,T1,STANDARD,1000", "DRIVER_02,T2,STANDARD,800", "DRIVER_01,T1,STANDARD,1000");

        DuplicateTripException failure = assertThrows(DuplicateTripException.class, () -> engine.settle(logs));

        assertEquals("trip T1 appears more than once, at trips_041.log line 1 and at trips_041.log line 3;"
                + " it would be paid twice", failure.getMessage());
    }

    @Test
    void theSameTripIdIsADuplicateEvenWhenTheOtherDetailsDiffer() {
        InMemoryTripLogSource logs = new InMemoryTripLogSource()
                .log("a.log", "DRIVER_01,T1,STANDARD,1000")
                .log("b.log", "DRIVER_02,T1,POOL,1200");

        assertThrows(DuplicateTripException.class, () -> engine.settle(logs));
    }

    @RepeatedTest(20)
    void namesTheSamePlacesWhateverOrderTheWorkersFinishIn() {
        InMemoryTripLogSource logs = new InMemoryTripLogSource();
        for (int i = 1; i <= 40; i++) {
            String repeatedOrNot = (i == 9 || i == 31) ? "DUP" : "T" + i;
            logs.log(String.format("trips_%03d.log", i), "DRIVER_01," + repeatedOrNot + ",STANDARD,1000");
        }
        SettlementEngine busyEngine = new SettlementEngine(new TripParser(), new EarningsPolicy(), 16);

        DuplicateTripException failure = assertThrows(DuplicateTripException.class, () -> busyEngine.settle(logs));

        assertEquals("trip DUP appears more than once, at trips_009.log line 1 and at trips_031.log line 1;"
                + " it would be paid twice", failure.getMessage());
    }

    @Test
    void closesEveryLogWhenADuplicateIsFound() {
        CountingTripLogSource logs = new CountingTripLogSource(new InMemoryTripLogSource()
                .log("a.log", "DRIVER_01,T1,STANDARD,1000")
                .log("b.log", "DRIVER_01,T1,STANDARD,1000")
                .log("c.log", "DRIVER_01,T3,STANDARD,1000"));

        assertThrows(SettlementFailedException.class, () -> engine.settle(logs));

        assertEquals(3, logs.readersOpened());
        assertEquals(3, logs.readersClosed());
    }
}
