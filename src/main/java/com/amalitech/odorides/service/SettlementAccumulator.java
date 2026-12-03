package com.amalitech.odorides.service;

import com.amalitech.odorides.domain.PoolTrip;
import com.amalitech.odorides.domain.Settlement;
import com.amalitech.odorides.domain.StandardTrip;
import com.amalitech.odorides.domain.Trip;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

final class SettlementAccumulator {
    private final Map<String, Long> earningsByDriver = new HashMap<>();
    private final Set<PoolTrip> poolTrips = new HashSet<>();

    void addTrip(Trip trip, long driverSharePesewas) {
        earningsByDriver.merge(trip.driverId(), driverSharePesewas, Math::addExact);
        asPoolTrip(trip).ifPresent(poolTrips::add);
    }

    void addSettlement(Settlement other) {
        other.earningsByDriver().forEach((driver, pesewas) -> earningsByDriver.merge(driver, pesewas, Math::addExact));
        poolTrips.addAll(other.poolTrips());
    }

    Settlement toSettlement() {
        return new Settlement(new TreeMap<>(earningsByDriver), poolTrips);
    }

    private static Optional<PoolTrip> asPoolTrip(Trip trip) {
        return switch (trip) {
            case StandardTrip standard -> Optional.empty();
            case PoolTrip pool -> Optional.of(pool);
        };
    }
}
