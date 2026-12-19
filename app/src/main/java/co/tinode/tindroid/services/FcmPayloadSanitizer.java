package co.tinode.tindroid.services;

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Reduces FCM data to the routing fields needed by Tinode synchronization.
 */
public final class FcmPayloadSanitizer {
    private static final String[] ALLOWED_FIELDS = {"what", "topic", "seq", "xfrom"};

    private FcmPayloadSanitizer() {
    }

    @NonNull
    public static Map<String, String> routingFields(@NonNull Map<String, String> payload) {
        Map<String, String> sanitized = new HashMap<>();
        for (String field : ALLOWED_FIELDS) {
            String value = payload.get(field);
            if (value != null) {
                sanitized.put(field, value);
            }
        }
        return Collections.unmodifiableMap(sanitized);
    }
}
