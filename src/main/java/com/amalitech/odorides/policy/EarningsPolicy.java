package com.amalitech.odorides.policy;

import com.amalitech.odorides.domain.PoolTrip;
import com.amalitech.odorides.domain.StandardTrip;
import com.amalitech.odorides.domain.Trip;

public final class EarningsPolicy {
    public static final int STANDARD_DRIVER_PERCENT = 80;

    public static final int POOL_DRIVER_PERCENT = 70;

    private static final int WHOLE = 100;

    public long driverSharePesewas(Trip trip) {
        return switch (trip) {
            case StandardTrip standard -> percentOf(standard.farePesewas(), STANDARD_DRIVER_PERCENT);
            case PoolTrip pool -> percentOf(pool.farePesewas(), POOL_DRIVER_PERCENT);
        };
    }

    private static long percentOf(long pesewas, int percent) {
        return Math.multiplyExact(pesewas, percent) / WHOLE;
    }
}
