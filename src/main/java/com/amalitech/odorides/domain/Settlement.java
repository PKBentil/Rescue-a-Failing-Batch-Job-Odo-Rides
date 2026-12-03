package com.amalitech.odorides.domain;

import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

public record Settlement(SortedMap<String, Long> earningsByDriver, long poolFaresPesewas, Set<String> poolNotes) {
    public Settlement {
        earningsByDriver = Collections.unmodifiableSortedMap(new TreeMap<>(earningsByDriver));
        poolNotes = Set.copyOf(poolNotes);
    }

    public long totalPaidToDriversPesewas() {
        long total = 0;
        for (long earned : earningsByDriver.values()) {
            total = Math.addExact(total, earned);
        }
        return total;
    }

    public int poolTripCount() {
        return poolNotes.size();
    }
}
