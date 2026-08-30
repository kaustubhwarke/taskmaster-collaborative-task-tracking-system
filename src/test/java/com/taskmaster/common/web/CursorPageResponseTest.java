package com.taskmaster.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CursorPageResponseTest {

    @Test
    void of_buildsEnvelopeWithGivenFields() {
        CursorPageResponse<String> response = CursorPageResponse.of(List.of("a", "b"), "next-cursor", true);

        assertThat(response.content()).containsExactly("a", "b");
        assertThat(response.nextCursor()).isEqualTo("next-cursor");
        assertThat(response.hasMore()).isTrue();
    }
}
