package com.amalitech.odorides.domain;

import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

public record Settlement(SortedMap<String, Long> earningsByDriver, Set<PoolTrip> poolTrips) {
    public Settlement {
        earningsByDriver = Collections.unmodifiableSortedMap(new TreeMap<>(earningsByDriver));
        poolTrips = Set.copyOf(poolTrips);
    }

    public long totalPaidToDriversPesewas() {
        long total = 0;
        for (long earned : earningsByDriver.values()) {
            total = Math.addExact(total, earned);
        }
        return total;
    }

    public long poolFaresPesewas() {
        long total = 0;
        for (PoolTrip pool : poolTrips) {
            total = Math.addExact(total, pool.farePesewas());
        }
        return total;
    }

    public int poolTripCount() {
        return poolTrips.size();
    }
}
