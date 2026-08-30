package com.taskmaster.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.taskmaster.common.exception.BadRequestException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CursorUtilsTest {

    @Test
    void encodeDecode_roundTripsSortValueAndId() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        UUID id = UUID.randomUUID();

        String cursor = CursorUtils.encode(now.toString(), id);
        CursorUtils.CursorKey decoded = CursorUtils.decode(cursor);

        assertThat(decoded.sortValue()).isEqualTo(now.toString());
        assertThat(decoded.id()).isEqualTo(id);
    }

    @Test
    void encode_withNullSortValue_decodesToNullSortValue() {
        UUID id = UUID.randomUUID();
        String cursor = CursorUtils.encode(null, id);

        CursorUtils.CursorKey decoded = CursorUtils.decode(cursor);

        assertThat(decoded.sortValue()).isNull();
        assertThat(decoded.id()).isEqualTo(id);
    }

    @Test
    void decode_rejectsGarbageInput() {
        assertThatThrownBy(() -> CursorUtils.decode("not-a-valid-cursor!!!"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void decode_rejectsWellFormedBase64WithInvalidUuid() {
        String malformed = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("2026-01-01T00:00:00Z|not-a-uuid".getBytes());

        assertThatThrownBy(() -> CursorUtils.decode(malformed)).isInstanceOf(BadRequestException.class);
    }
}
