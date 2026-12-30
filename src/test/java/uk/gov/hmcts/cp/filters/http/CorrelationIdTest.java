package uk.gov.hmcts.cp.filters.http;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdTest {

    @Test
    void a_uuid_should_be_valid() {
        assertThat(CorrelationId.isValid(UUID.randomUUID().toString())).isTrue();
    }

    @Test
    void a_hyphenless_uuid_of_thirty_two_characters_should_be_valid() {
        assertThat(CorrelationId.isValid("3f2b8c1e7d4a4e9b9c612a5d0f8e4b17")).isTrue();
    }

    @Test
    void a_value_that_is_not_a_uuid_should_be_valid() {
        assertThat(CorrelationId.isValid("abc.123_XYZ-7.abc.123_XYZ-7.abc1")).isTrue();
    }

    @Test
    void a_value_of_sixty_four_characters_should_be_valid() {
        assertThat(CorrelationId.isValid("a".repeat(64))).isTrue();
    }

    @Test
    void a_value_of_thirty_two_characters_should_be_valid() {
        assertThat(CorrelationId.isValid("a".repeat(32))).isTrue();
    }

    @Test
    void a_value_of_thirty_one_characters_should_be_invalid() {
        assertThat(CorrelationId.isValid("a".repeat(31))).isFalse();
    }

    @Test
    void a_value_of_sixty_five_characters_should_be_invalid() {
        assertThat(CorrelationId.isValid("a".repeat(65))).isFalse();
    }

    @Test
    void a_long_enough_value_with_illegal_characters_should_be_invalid() {
        assertThat(CorrelationId.isValid("not valid!.abc.123_XYZ-7.abc.123")).isFalse();
        assertThat(CorrelationId.isValid("slash/separated.abc.123_XYZ-7.abc")).isFalse();
        assertThat(CorrelationId.isValid("new\nline.abc.123_XYZ-7.abc.12345")).isFalse();
    }

    @Test
    void a_missing_or_blank_value_should_be_invalid() {
        assertThat(CorrelationId.isValid(null)).isFalse();
        assertThat(CorrelationId.isValid("")).isFalse();
        assertThat(CorrelationId.isValid(" ".repeat(40))).isFalse();
    }
}
