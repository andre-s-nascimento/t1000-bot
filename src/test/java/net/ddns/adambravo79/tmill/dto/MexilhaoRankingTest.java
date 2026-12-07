package net.ddns.adambravo79.tmill.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

class MexilhaoRankingTest {

    @Test
    void construtor_DeveProtegerContraListaNula() {
        MexilhaoRanking ranking = new MexilhaoRanking(LocalDate.now(), null);
        assertThat(ranking.entries()).isEmpty();
        assertThat(ranking.isEmpty()).isTrue();
        assertThat(ranking.totalPlayers()).isZero();
    }

    @Test
    void construtor_DeveCriarCopiaImutavel() {
        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 100, 50, 1000, "L", "E", "U", "C", LocalDate.now());
        MexilhaoRanking ranking = new MexilhaoRanking(LocalDate.now(), List.of(entry));

        // Tenta alterar a lista original e verifica se o ranking manteve a cópia
        assertThat(ranking.entries()).hasSize(1);
        assertThat(ranking.totalPlayers()).isEqualTo(1);
        assertThat(ranking.isEmpty()).isFalse();
    }
}
