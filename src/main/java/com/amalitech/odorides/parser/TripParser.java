package com.amalitech.odorides.parser;

import com.amalitech.odorides.domain.PoolTrip;
import com.amalitech.odorides.domain.StandardTrip;
import com.amalitech.odorides.domain.Trip;
import com.amalitech.odorides.exception.InvalidTripRecordException;

public final class TripParser {
    private static final int FIELD_COUNT = 4;

    public Trip parse(String line) throws InvalidTripRecordException {
        String[] fields = line.split(",", -1);
        if (fields.length != FIELD_COUNT) {
            throw new InvalidTripRecordException(
                    "expected " + FIELD_COUNT + " comma-separated fields but found " + fields.length);
        }
        String driverId = fields[0];
        String tripId = fields[1];
        String typeCode = fields[2];
        long farePesewas = parseFare(fields[3]);

        try {
            return switch (typeCode) {
                case StandardTrip.LOG_CODE -> new StandardTrip(driverId, tripId, farePesewas);
                case PoolTrip.LOG_CODE -> new PoolTrip(driverId, tripId, farePesewas);
                default -> throw new InvalidTripRecordException("unknown trip type '" + typeCode + "'");
            };
        } catch (IllegalArgumentException invalidField) {
            throw new InvalidTripRecordException(invalidField.getMessage(), invalidField);
        }
    }

    private static long parseFare(String text) throws InvalidTripRecordException {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException notANumber) {
            throw new InvalidTripRecordException(
                    "fare is not a whole number of pesewas: '" + text + "'", notANumber);
        }
    }
}
