package com.amalitech.odorides.source;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

public final class CountingTripLogSource implements TripLogSource {
    private final TripLogSource delegate;
    private final AtomicInteger readersOpened = new AtomicInteger();
    private final AtomicInteger readersClosed = new AtomicInteger();

    public CountingTripLogSource(TripLogSource delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    @Override
    public List<TripLog> logs() throws IOException {
        return delegate.logs().stream().<TripLog>map(CountingTripLog::new).toList();
    }

    public int readersOpened() {
        return readersOpened.get();
    }

    public int readersClosed() {
        return readersClosed.get();
    }

    private final class CountingTripLog implements TripLog {
        private final TripLog log;

        CountingTripLog(TripLog log) {
            this.log = log;
        }

        @Override
        public String name() {
            return log.name();
        }

        @Override
        public BufferedReader open() throws IOException {
            BufferedReader reader = log.open();
            readersOpened.incrementAndGet();
            return new BufferedReader(reader) {
                private boolean closed;

                @Override
                public void close() throws IOException {
                    if (!closed) {
                        closed = true;
                        readersClosed.incrementAndGet();
                    }
                    super.close();
                }
            };
        }
    }
}
