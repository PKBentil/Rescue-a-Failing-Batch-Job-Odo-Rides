package com.amalitech.odorides.domain;

public record StandardTrip(String driverId, String tripId, long farePesewas) implements Trip {
    public static final String LOG_CODE = "STANDARD";

    public StandardTrip {
        TripFields.requireValid(driverId, tripId, farePesewas);
    }
}
