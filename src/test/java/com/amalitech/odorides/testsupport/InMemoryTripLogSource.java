package com.amalitech.odorides.testsupport;

import com.amalitech.odorides.source.TripLog;
import com.amalitech.odorides.source.TripLogSource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

public final class InMemoryTripLogSource implements TripLogSource {
    private final List<TripLog> logs = new ArrayList<>();

    public InMemoryTripLogSource log(String name, String... lines) {
        String content = String.join("\n", lines);
        logs.add(new TripLog() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public BufferedReader open() {
                return new BufferedReader(new StringReader(content));
            }
        });
        return this;
    }

    public InMemoryTripLogSource unreadableLog(String name) {
        logs.add(new TripLog() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public BufferedReader open() throws IOException {
                throw new IOException("disk error");
            }
        });
        return this;
    }

    @Override
    public List<TripLog> logs() {
        return List.copyOf(logs);
    }
}
