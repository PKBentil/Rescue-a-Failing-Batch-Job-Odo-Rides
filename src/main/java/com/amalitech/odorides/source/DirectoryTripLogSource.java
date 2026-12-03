package com.amalitech.odorides.source;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class DirectoryTripLogSource implements TripLogSource {
    private static final String LOG_FILE_PATTERN = "*.log";

    private final Path directory;

    public DirectoryTripLogSource(Path directory) {
        this.directory = Objects.requireNonNull(directory, "directory");
    }

    @Override
    public List<TripLog> logs() throws IOException {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory, LOG_FILE_PATTERN)) {
            for (Path file : entries) {
                files.add(file);
            }
        }
        files.sort(null);
        return files.stream().<TripLog>map(FileTripLog::new).toList();
    }

    private record FileTripLog(Path file) implements TripLog {
        @Override
        public String name() {
            return file.toString();
        }

        @Override
        public BufferedReader open() throws IOException {
            return Files.newBufferedReader(file, StandardCharsets.UTF_8);
        }
    }
}
