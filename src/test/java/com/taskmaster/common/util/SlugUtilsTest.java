package com.taskmaster.common.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SlugUtilsTest {

    @Test
    void slugify_lowercasesAndHyphenates() {
        assertThat(SlugUtils.slugify("Engineering Team!")).isEqualTo("engineering-team");
    }

    @Test
    void slugify_trimsLeadingAndTrailingHyphens() {
        assertThat(SlugUtils.slugify("  ---Ops--- ")).isEqualTo("ops");
    }

    @Test
    void slugify_collapsesConsecutiveNonAlphanumerics() {
        assertThat(SlugUtils.slugify("A///B   C")).isEqualTo("a-b-c");
    }

    @Test
    void slugify_fallsBackToDefaultWhenInputHasNoAlphanumerics() {
        assertThat(SlugUtils.slugify("!!!")).isEqualTo("team");
    }
}
