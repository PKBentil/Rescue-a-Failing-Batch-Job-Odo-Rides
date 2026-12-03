package com.amalitech.odorides.domain;

public sealed interface Trip permits StandardTrip, PoolTrip {
    String driverId();

    String tripId();

    long farePesewas();
}
