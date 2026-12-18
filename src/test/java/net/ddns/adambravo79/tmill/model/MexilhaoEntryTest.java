package net.ddns.adambravo79.tmill.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.Month;

import org.junit.jupiter.api.Test;

class MexilhaoEntryTest {

    private final LocalDate dataTeste = LocalDate.of(2026, Month.DECEMBER, 7);

    @Test
    void deveValidarPlayerName() {
        // Nulo
        assertThatThrownBy(
                        () -> new MexilhaoEntry(null, 1, 100, 1000, "L", "E", "U", "C", dataTeste))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("playerName obrigatório");

        // Em branco
        assertThatThrownBy(
                        () -> new MexilhaoEntry("   ", 1, 100, 1000, "L", "E", "U", "C", dataTeste))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("playerName obrigatório");
    }

    @Test
    void deveTruncarPlayerNameSeMaiorQue64Caracteres() {
        String nomeLongo = "A".repeat(70);
        MexilhaoEntry entry =
                new MexilhaoEntry(nomeLongo, 1, 100, 1000, "L", "E", "U", "C", dataTeste);

        assertThat(entry.playerName()).hasSize(64);
    }

    @Test
    void deveFazerStripNoPlayerName() {
        MexilhaoEntry entry =
                new MexilhaoEntry("  André  ", 1, 100, 1000, "L", "E", "U", "C", dataTeste);

        assertThat(entry.playerName()).isEqualTo("André");
    }

    @Test
    void deveValidarPoints() {
        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        "Teste", 1, -10, 1000, "L", "E", "U", "C", dataTeste))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("points inválido");
    }

    @Test
    void deveValidarDepthMeters() {
        assertThatThrownBy(
                        () ->
                                new MexilhaoEntry(
                                        "Teste", 1, 100, -100, "L", "E", "U", "C", dataTeste))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("depthMeters inválido");
    }

    @Test
    void deveAplicarDataPadraoSeNula() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 100, 1000, null, null, null, null, null);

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
                new MexilhaoEntry("Teste", 1, 280, 2800, "L", "E", "U", "C", dataTeste);
        assertThat(entry1.displayDepth()).isEqualTo("2.800 m");

        // Teste sem milhar
        MexilhaoEntry entry2 =
                new MexilhaoEntry("Teste", 1, 85, 850, "L", "E", "U", "C", dataTeste);
        assertThat(entry2.displayDepth()).isEqualTo("850 m");
    }

    @Test
    void withFixedDepthDeveCorrigirProfundidadeSeZero() {
        MexilhaoEntry entry = new MexilhaoEntry("Teste", 1, 150, 0, "L", "E", "U", "C", dataTeste);
        MexilhaoEntry fixed = entry.withFixedDepth();

        assertThat(fixed.depthMeters()).isEqualTo(1500); // 150 * 10
        assertThat(fixed).isNotSameAs(entry); // Deve criar uma nova instância
    }

    @Test
    void withFixedDepthNaoDeveAlterarSeJaTemValor() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 150, 1234, "L", "E", "U", "C", dataTeste);
        MexilhaoEntry fixed = entry.withFixedDepth();

        assertThat(fixed.depthMeters()).isEqualTo(1234);
        assertThat(fixed).isSameAs(entry); // Deve retornar a mesma instância
    }
}
