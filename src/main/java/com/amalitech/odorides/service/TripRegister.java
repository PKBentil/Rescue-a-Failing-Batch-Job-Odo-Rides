package com.amalitech.odorides.service;

import com.amalitech.odorides.exception.DuplicateTripException;

import java.util.LinkedHashMap;
import java.util.Map;

final class TripRegister {
    private final Map<String, String> whereFirstSeen = new LinkedHashMap<>();

    void record(String tripId, String location) throws DuplicateTripException {
        String firstSeenAt = whereFirstSeen.putIfAbsent(tripId, location);
        if (firstSeenAt != null) {
            throw new DuplicateTripException(tripId, firstSeenAt, location);
        }
    }

    void recordAll(TripRegister other) throws DuplicateTripException {
        for (Map.Entry<String, String> trip : other.whereFirstSeen.entrySet()) {
            record(trip.getKey(), trip.getValue());
        }
    }
}
