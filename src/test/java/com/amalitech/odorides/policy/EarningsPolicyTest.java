package com.amalitech.odorides.policy;

import com.amalitech.odorides.domain.PoolTrip;
import com.amalitech.odorides.domain.StandardTrip;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EarningsPolicyTest {
    private final EarningsPolicy policy = new EarningsPolicy();

    @ParameterizedTest(name = "standard fare {0} pays the driver {1}")
    @CsvSource({
            "4263, 3410",
            "1500, 1200",
            "1999, 1599",
            "0,    0",
    })
    void standardRideDriverKeepsEightyPercentRoundedDown(long fare, long expectedShare) {
        assertEquals(expectedShare, policy.driverSharePesewas(new StandardTrip("DRIVER_01", "T1", fare)));
    }

    @ParameterizedTest(name = "pool fare {0} pays the driver {1}")
    @CsvSource({
            "6741, 4718",
            "1500, 1050",
            "1,    0",
    })
    void poolRideDriverKeepsSeventyPercentRoundedDown(long fare, long expectedShare) {
        assertEquals(expectedShare, policy.driverSharePesewas(new PoolTrip("DRIVER_01", "T1", fare)));
    }

    @Test
    void aFareTooLargeToCalculateFailsInsteadOfWrappingRound() {
        assertThrows(ArithmeticException.class,
                () -> policy.driverSharePesewas(new StandardTrip("DRIVER_01", "T1", Long.MAX_VALUE)));
    }
}
