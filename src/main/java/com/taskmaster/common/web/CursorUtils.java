package com.taskmaster.common.web;

import com.taskmaster.common.exception.BadRequestException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

/**
 * Encodes/decodes the opaque keyset-pagination cursor used by the task listing endpoint. The
 * cursor is the last-seen {@code (sortValue, id)} tuple, base64-encoded so clients treat it as an
 * opaque token. {@code sortValue} is a raw string representation of whichever column is being
 * sorted on (an ISO-8601 instant for date columns, an integer ordinal for enum columns) —
 * interpretation is the caller's responsibility.
 */
public final class CursorUtils {

    private static final String DELIMITER = "|";

    private CursorUtils() {
    }

    public static String encode(String sortValue, UUID id) {
        String raw = (sortValue == null ? "" : sortValue) + DELIMITER + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static CursorKey decode(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            int idx = raw.lastIndexOf(DELIMITER);
            String sortPart = raw.substring(0, idx);
            String idPart = raw.substring(idx + 1);
            return new CursorKey(sortPart.isEmpty() ? null : sortPart, UUID.fromString(idPart));
        } catch (Exception ex) {
            throw new BadRequestException("Invalid pagination cursor");
        }
    }

    public record CursorKey(String sortValue, UUID id) {
    }
}
