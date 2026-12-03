package com.amalitech.odorides.service;

import com.amalitech.odorides.domain.PoolTrip;
import com.amalitech.odorides.domain.Settlement;
import com.amalitech.odorides.domain.StandardTrip;
import com.amalitech.odorides.domain.Trip;
import com.amalitech.odorides.policy.EarningsPolicy;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

final class SettlementAccumulator {
    private final Map<String, Long> earningsByDriver = new HashMap<>();
    private final Set<String> poolNotes = new HashSet<>();
    private long poolFaresPesewas;

    void addTrip(Trip trip, long driverSharePesewas) {
        earningsByDriver.merge(trip.driverId(), driverSharePesewas, Math::addExact);

        switch (trip) {
            case StandardTrip standard -> {
            }
            case PoolTrip pool -> {
                poolFaresPesewas = Math.addExact(poolFaresPesewas, pool.farePesewas());
                poolNotes.add(poolNote(pool));
            }
        }
    }

    void addSettlement(Settlement other) {
        other.earningsByDriver().forEach((driver, pesewas) -> earningsByDriver.merge(driver, pesewas, Math::addExact));
        poolFaresPesewas = Math.addExact(poolFaresPesewas, other.poolFaresPesewas());
        poolNotes.addAll(other.poolNotes());
    }

    Settlement toSettlement() {
        return new Settlement(new TreeMap<>(earningsByDriver), poolFaresPesewas, poolNotes);
    }

    private static String poolNote(PoolTrip pool) {
        return "Pool trip " + pool.tripId() + " for " + pool.driverId() + ": fare " + pool.farePesewas()
                + ", driver share " + EarningsPolicy.POOL_DRIVER_PERCENT + "%";
    }
}
