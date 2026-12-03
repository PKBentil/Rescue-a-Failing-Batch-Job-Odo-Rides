package com.amalitech.odorides.domain;

public record PoolTrip(String driverId, String tripId, long farePesewas) implements Trip {
    public static final String LOG_CODE = "POOL";

    public PoolTrip {
        TripFields.requireValid(driverId, tripId, farePesewas);
    }
}
