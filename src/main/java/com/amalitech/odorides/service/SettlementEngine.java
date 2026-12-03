package com.amalitech.odorides.service;

import com.amalitech.odorides.domain.Settlement;
import com.amalitech.odorides.domain.Trip;
import com.amalitech.odorides.exception.InvalidTripRecordException;
import com.amalitech.odorides.exception.SettlementFailedException;
import com.amalitech.odorides.parser.TripParser;
import com.amalitech.odorides.policy.EarningsPolicy;
import com.amalitech.odorides.source.TripLog;
import com.amalitech.odorides.source.TripLogSource;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class SettlementEngine {
    private final TripParser parser;
    private final EarningsPolicy policy;
    private final int threads;

    public SettlementEngine(TripParser parser, EarningsPolicy policy, int threads) {
        if (threads < 1) {
            throw new IllegalArgumentException("threads must be at least 1, was " + threads);
        }
        this.parser = Objects.requireNonNull(parser, "parser");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.threads = threads;
    }

    public Settlement settle(TripLogSource source) throws SettlementFailedException {
        List<Callable<LogSettlement>> tasks = listLogs(source).stream()
                .<Callable<LogSettlement>>map(log -> () -> settleLog(log))
                .toList();

        SettlementAccumulator day = new SettlementAccumulator();
        TripRegister tripsToday = new TripRegister();
        try (ExecutorService workers = Executors.newFixedThreadPool(threads)) {
            for (Future<LogSettlement> logResult : workers.invokeAll(tasks)) {
                LogSettlement settledLog = logResult.get();
                tripsToday.recordAll(settledLog.trips());
                day.addSettlement(settledLog.settlement());
            }
        } catch (ExecutionException workerFailed) {
            throw asSettlementFailure(workerFailed.getCause());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new SettlementFailedException("settlement was interrupted before it finished", interrupted);
        }
        return day.toSettlement();
    }

    private LogSettlement settleLog(TripLog log) throws SettlementFailedException {
        SettlementAccumulator logTally = new SettlementAccumulator();
        TripRegister tripsInLog = new TripRegister();
        int lineNumber = 0;
        try (BufferedReader reader = log.open()) {
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                Trip trip = parser.parse(line);
                tripsInLog.record(trip.tripId(), log.name() + " line " + lineNumber);
                logTally.addTrip(trip, policy.driverSharePesewas(trip));
            }
        } catch (InvalidTripRecordException badLine) {
            throw new SettlementFailedException(
                    log.name() + " line " + lineNumber + ": " + badLine.getMessage(), badLine);
        } catch (IOException unreadable) {
            throw new SettlementFailedException(
                    "could not read " + log.name() + ": " + unreadable.getMessage(), unreadable);
        }
        return new LogSettlement(logTally.toSettlement(), tripsInLog);
    }

    private static List<TripLog> listLogs(TripLogSource source) throws SettlementFailedException {
        try {
            return source.logs();
        } catch (IOException unreadable) {
            throw new SettlementFailedException("could not list the trip logs: " + unreadable.getMessage(), unreadable);
        }
    }

    private static SettlementFailedException asSettlementFailure(Throwable cause) {
        if (cause instanceof SettlementFailedException failure) {
            return failure;
        }
        return new SettlementFailedException("a worker failed unexpectedly: " + cause, cause);
    }
}
