package com.amalitech.odorides.service;

import com.amalitech.odorides.domain.PoolTrip;
import com.amalitech.odorides.domain.Settlement;
import com.amalitech.odorides.exception.InvalidTripRecordException;
import com.amalitech.odorides.exception.SettlementFailedException;
import com.amalitech.odorides.parser.TripParser;
import com.amalitech.odorides.policy.EarningsPolicy;
import com.amalitech.odorides.source.CountingTripLogSource;
import com.amalitech.odorides.testsupport.InMemoryTripLogSource;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SettlementEngineTest {
    private final SettlementEngine engine = new SettlementEngine(new TripParser(), new EarningsPolicy(), 4);

    @Test
    void addsUpEachDriversSharesAcrossLogs() throws Exception {
        InMemoryTripLogSource logs = new InMemoryTripLogSource()
                .log("morning.log",
                        "DRIVER_01,T1,STANDARD,4263",
                        "DRIVER_02,T2,POOL,6741")
                .log("evening.log",
                        "DRIVER_01,T3,POOL,1500",
                        "DRIVER_02,T4,STANDARD,1000");

        Settlement settlement = engine.settle(logs);

        assertEquals(Map.of("DRIVER_01", 4460L, "DRIVER_02", 5518L), settlement.earningsByDriver());
        assertEquals(9978, settlement.totalPaidToDriversPesewas());
        assertEquals(8241, settlement.poolFaresPesewas());
        assertEquals(Set.of(
                        new PoolTrip("DRIVER_02", "T2", 6741),
                        new PoolTrip("DRIVER_01", "T3", 1500)),
                settlement.poolTrips());
    }

    @Test
    void reportsDriversInIdOrder() throws Exception {
        InMemoryTripLogSource logs = new InMemoryTripLogSource()
                .log("a.log", "DRIVER_10,T1,STANDARD,100", "DRIVER_02,T2,STANDARD,100", "DRIVER_07,T3,STANDARD,100");

        Settlement settlement = engine.settle(logs);

        assertEquals("[DRIVER_02, DRIVER_07, DRIVER_10]", settlement.earningsByDriver().keySet().toString());
    }

    @Test
    void ignoresBlankLines() throws Exception {
        InMemoryTripLogSource logs = new InMemoryTripLogSource()
                .log("a.log", "DRIVER_01,T1,STANDARD,1000", "", "   ", "DRIVER_01,T2,STANDARD,1000");

        assertEquals(1600, engine.settle(logs).totalPaidToDriversPesewas());
    }

    @Test
    void anUnknownTripTypeFailsTheWholeSettlementAndSaysWhere() {
        InMemoryTripLogSource logs = new InMemoryTripLogSource()
                .log("good.log", "DRIVER_01,T1,STANDARD,1000")
                .log("new-feature.log", "DRIVER_02,T2,STANDARD,1000", "DRIVER_02,T3,DELIVERY,2500");

        SettlementFailedException failure = assertThrows(SettlementFailedException.class, () -> engine.settle(logs));

        assertEquals("new-feature.log line 2: unknown trip type 'DELIVERY'", failure.getMessage());
        assertInstanceOf(InvalidTripRecordException.class, failure.getCause());
    }

    @Test
    void anUnreadableLogFailsTheWholeSettlement() {
        InMemoryTripLogSource logs = new InMemoryTripLogSource()
                .log("good.log", "DRIVER_01,T1,STANDARD,1000")
                .unreadableLog("missing.log");

        SettlementFailedException failure = assertThrows(SettlementFailedException.class, () -> engine.settle(logs));

        assertEquals("could not read missing.log: disk error", failure.getMessage());
        assertInstanceOf(IOException.class, failure.getCause());
    }

    @Test
    void closesEveryLogEvenWhenTheSettlementFails() {
        CountingTripLogSource logs = new CountingTripLogSource(new InMemoryTripLogSource()
                .log("good-1.log", "DRIVER_01,T1,STANDARD,1000")
                .log("broken.log", "DRIVER_01,T2,STANDARD,not-a-number")
                .log("good-2.log", "DRIVER_01,T3,STANDARD,1000"));

        assertThrows(SettlementFailedException.class, () -> engine.settle(logs));

        assertEquals(3, logs.readersOpened());
        assertEquals(3, logs.readersClosed());
    }

    @Test
    void aSettlementWithNoLogsIsEmptyNotAnError() throws Exception {
        Settlement settlement = engine.settle(new InMemoryTripLogSource());

        assertEquals(0, settlement.totalPaidToDriversPesewas());
        assertEquals(0, settlement.poolTripCount());
    }

    @Test
    void needsAtLeastOneThread() {
        assertThrows(IllegalArgumentException.class, () -> new SettlementEngine(new TripParser(), new EarningsPolicy(), 0));
    }
}
