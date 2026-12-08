package net.ddns.adambravo79.tmill.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MexilhaoEntryTest {

    @Test
    void deveValidarPlayerName() {
        // Nulo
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

        // Em branco
        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        "   ",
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
    void deveTruncarPlayerNameSeMaiorQue64Caracteres() {
        String nomeLongo = "A".repeat(70);
        MexilhaoEntry entry =
                new MexilhaoEntry(nomeLongo, 1, 100, 50, 1000, "L", "E", "U", "C", LocalDate.now());

        assertThat(entry.playerName()).hasSize(64);
    }

    @Test
    void deveFazerStripNoPlayerName() {
        MexilhaoEntry entry =
                new MexilhaoEntry(
                        "  André  ", 1, 100, 50, 1000, "L", "E", "U", "C", LocalDate.now());
        assertThat(entry.playerName()).isEqualTo("André");
    }

    @Test
    void deveValidarPoints() {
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

    @ParameterizedTest
    @ValueSource(ints = {-1, 101})
    void deveValidarPercentile(int percentilInvalido) {
        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        "Teste",
                                        1,
                                        100,
                                        percentilInvalido,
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
    void deveValidarDepthMeters() {
        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        "Teste",
                                        1,
                                        100,
                                        50,
                                        -100,
                                        "L",
                                        "E",
                                        "U",
                                        "C",
                                        LocalDate.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("depthMeters inválido");
    }

    @Test
    void deveAplicarDataPadraoSeNula() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 100, 50, 1000, null, null, null, null, null);

        assertThat(entry.playedAt()).isEqualTo(LocalDate.now());
        assertThat(entry.layer()).isEmpty();
        assertThat(entry.emojis()).isEmpty();
        assertThat(entry.shareUrl()).isEmpty();
        assertThat(entry.shareCode()).isEmpty();
    }

    @Test
    void deveFormatarDisplayDepthCorretamente() {
        // Teste com milhar
        MexilhaoEntry entry1 =
                new MexilhaoEntry("Teste", 1, 280, 50, 2800, "L", "E", "U", "C", LocalDate.now());
        assertThat(entry1.displayDepth()).isEqualTo("2.800 m");

        // Teste sem milhar
        MexilhaoEntry entry2 =
                new MexilhaoEntry("Teste", 1, 85, 50, 850, "L", "E", "U", "C", LocalDate.now());
        assertThat(entry2.displayDepth()).isEqualTo("850 m");
    }

    @Test
    void deveCalcularTopPercentCorretamente() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 100, 74, 1000, "L", "E", "U", "C", LocalDate.now());
        assertThat(entry.topPercent()).isEqualTo(26);
    }

    @Test
    void withFixedDepthDeveCorrigirProfundidadeSeZero() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 150, 50, 0, "L", "E", "U", "C", LocalDate.now());
        MexilhaoEntry fixed = entry.withFixedDepth();

        assertThat(fixed.depthMeters()).isEqualTo(1500); // 150 * 10
        assertThat(fixed).isNotSameAs(entry); // Deve criar uma nova instância
    }

    @Test
    void withFixedDepthNaoDeveAlterarSeJaTemValor() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 150, 50, 1234, "L", "E", "U", "C", LocalDate.now());
        MexilhaoEntry fixed = entry.withFixedDepth();

        assertThat(fixed.depthMeters()).isEqualTo(1234);
        assertThat(fixed).isSameAs(entry); // Deve retornar a mesma instância
    }
}
