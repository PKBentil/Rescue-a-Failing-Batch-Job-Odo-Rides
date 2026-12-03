package com.amalitech.odorides.source;

import java.io.IOException;
import java.util.List;

public interface TripLogSource {
    List<TripLog> logs() throws IOException;
}
