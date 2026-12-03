package com.amalitech.odorides.exception;

public final class DuplicateTripException extends SettlementFailedException {
    private final String tripId;

    public DuplicateTripException(String tripId, String firstSeenAt, String seenAgainAt) {
        super("trip " + tripId + " appears more than once, at " + firstSeenAt + " and at " + seenAgainAt
                + "; it would be paid twice");
        this.tripId = tripId;
    }

    public String tripId() {
        return tripId;
    }
}
