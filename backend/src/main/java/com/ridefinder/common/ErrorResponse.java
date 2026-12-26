package com.ridefinder.common;

import java.time.Instant;
import java.util.Map;

/** Consistent error body for every non-2xx API response. */
public record ErrorResponse(Instant timestamp, int status, String code, String message, String path,
                            Map<String, String> fieldErrors) {
}
