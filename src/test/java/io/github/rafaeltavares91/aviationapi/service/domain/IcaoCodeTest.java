package io.github.rafaeltavares91.aviationapi.service.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.rafaeltavares91.aviationapi.exception.InvalidIcaoCodeException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IcaoCodeTest {
    @ParameterizedTest
    @ValueSource(strings = {"KMCI", "kmci", "  KmCi "})
    void normalizesToUppercase(String input) {
        assertThat(IcaoCode.of(input).value()).isEqualTo("KMCI");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "    ", "MCI", "KMCIA", "KMC1", "K CI", "KMCÍ"})
    void requiresFourAsciiLetters(String input) {
        assertThatThrownBy(() -> IcaoCode.of(input)).isInstanceOf(InvalidIcaoCodeException.class);
    }
}
