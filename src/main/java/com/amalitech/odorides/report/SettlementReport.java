package com.amalitech.odorides.report;

import com.amalitech.odorides.domain.Settlement;

import java.io.PrintStream;

public final class SettlementReport {
    public void printTo(Settlement settlement, PrintStream out) {
        out.println("Earnings per driver (pesewas):");
        settlement.earningsByDriver().forEach((driver, pesewas) -> out.println("  " + driver + ": " + pesewas));
        out.println("Pool fares collected: " + settlement.poolFaresPesewas()
                + " (" + settlement.poolTripCount() + " pool trips)");
        out.println("Total paid to drivers: " + settlement.totalPaidToDriversPesewas());
    }
}
