package com.amalitech.odorides.domain;

final class TripFields {
    private TripFields() {
    }

    static void requireValid(String driverId, String tripId, long farePesewas) {
        if (driverId == null || driverId.isBlank()) {
            throw new IllegalArgumentException("driver id is missing");
        }
        if (tripId == null || tripId.isBlank()) {
            throw new IllegalArgumentException("trip id is missing");
        }
        if (farePesewas < 0) {
            throw new IllegalArgumentException("fare cannot be negative: " + farePesewas);
        }
    }
}
