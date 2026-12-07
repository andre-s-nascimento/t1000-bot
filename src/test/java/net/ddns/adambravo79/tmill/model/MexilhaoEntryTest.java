package net.ddns.adambravo79.tmill.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class MexilhaoEntryTest {

    @Test
    void construtor_DeveValidarPlayerName() {
        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        null,
                                        1,
                                        100,
                                        50,
                                        1000,
                                        "L",
                                        "E",
                                        "U",
                                        "C",
                                        LocalDate.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("playerName obrigatório");

        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        "  ",
                                        1,
                                        100,
                                        50,
                                        1000,
                                        "L",
                                        "E",
                                        "U",
                                        "C",
                                        LocalDate.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("playerName obrigatório");
    }

    @Test
    void construtor_DeveValidarPontuacao() {
        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        "Teste",
                                        1,
                                        -10,
                                        50,
                                        1000,
                                        "L",
                                        "E",
                                        "U",
                                        "C",
                                        LocalDate.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("points inválido");
    }

    @Test
    void construtor_DeveValidarPercentil() {
        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        "Teste",
                                        1,
                                        100,
                                        -1,
                                        1000,
                                        "L",
                                        "E",
                                        "U",
                                        "C",
                                        LocalDate.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("percentile inválido");

        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        "Teste",
                                        1,
                                        100,
                                        101,
                                        1000,
                                        "L",
                                        "E",
                                        "U",
                                        "C",
                                        LocalDate.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("percentile inválido");
    }

    @Test
    void construtor_DeveAplicarDataPadraoSeNula() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 100, 50, 1000, null, null, null, null, null);
        assertThat(entry.playedAt()).isEqualTo(LocalDate.now());
        assertThat(entry.layer()).isEmpty();
    }

    @Test
    void displayDepth_DeveFormatarComPontoMilhar() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 280, 50, 2800, "L", "E", "U", "C", LocalDate.now());
        assertThat(entry.displayDepth()).isEqualTo("2.800 m");
    }

    @Test
    void topPercent_DeveInverterPercentil() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 100, 74, 1000, "L", "E", "U", "C", LocalDate.now());
        assertThat(entry.topPercent()).isEqualTo(26);
    }

    @Test
    void withFixedDepth_DeveCorrigirProfundidadeSeZero() {
        // Profundidade 0, deve ser corrigida para points * 10
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 150, 50, 0, "L", "E", "U", "C", LocalDate.now());
        MexilhaoEntry fixed = entry.withFixedDepth();
        assertThat(fixed.depthMeters()).isEqualTo(1500);
    }

    @Test
    void withFixedDepth_NaoDeveAlterarSeJaTemValor() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 150, 50, 1234, "L", "E", "U", "C", LocalDate.now());
        MexilhaoEntry fixed = entry.withFixedDepth();
        assertThat(fixed.depthMeters()).isEqualTo(1234);
    }
}
