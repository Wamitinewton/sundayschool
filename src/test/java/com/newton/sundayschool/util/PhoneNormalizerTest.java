package com.newton.sundayschool.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNormalizerTest {

    private final PhoneNormalizer normalizer = new PhoneNormalizer();

    @Test
    void normalise_withAlready254Format_returnsUnchanged() {
        assertThat(normalizer.normalise("254712345678")).isEqualTo("254712345678");
    }

    @Test
    void normalise_withE164PlusPrefix_stripsPlus() {
        assertThat(normalizer.normalise("+254712345678")).isEqualTo("254712345678");
    }

    @Test
    void normalise_withLeadingZero_converts() {
        assertThat(normalizer.normalise("0712345678")).isEqualTo("254712345678");
    }

    @Test
    void normalise_withNineDigits_prefixes254() {
        assertThat(normalizer.normalise("712345678")).isEqualTo("254712345678");
    }

    @Test
    void normalise_withHyphensAndSpaces_stripsNonDigits() {
        assertThat(normalizer.normalise("+254-712-345-678")).isEqualTo("254712345678");
    }

    @Test
    void normalise_withNull_returnsNull() {
        assertThat(normalizer.normalise(null)).isNull();
    }
}
