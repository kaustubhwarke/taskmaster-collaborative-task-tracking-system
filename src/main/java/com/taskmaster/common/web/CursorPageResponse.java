package com.taskmaster.common.web;

import java.util.List;

/**
 * Response envelope for keyset/cursor-paginated endpoints (used for the primary task listing).
 */
public record CursorPageResponse<T>(
        List<T> content,
        String nextCursor,
        boolean hasMore
) {

    public static <T> CursorPageResponse<T> of(List<T> content, String nextCursor, boolean hasMore) {
        return new CursorPageResponse<>(content, nextCursor, hasMore);
    }
}
