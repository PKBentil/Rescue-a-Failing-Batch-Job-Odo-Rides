package com.amalitech.odorides.source;

import java.io.BufferedReader;
import java.io.IOException;

public interface TripLog {
    String name();

    BufferedReader open() throws IOException;
}
