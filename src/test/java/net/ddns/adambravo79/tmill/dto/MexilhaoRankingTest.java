package net.ddns.adambravo79.tmill.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

class MexilhaoRankingTest {

    private final LocalDate dataTeste = LocalDate.of(2026, 12, 7);

    @Test
    void deveProtegerContraListaNula() {
        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, null);

        assertThat(ranking.entries()).isNotNull().isEmpty();
        assertThat(ranking.isEmpty()).isTrue();
        assertThat(ranking.totalPlayers()).isZero();
    }

    @Test
    void deveCriarCopiaImutavelDaLista() {
        // Criamos uma lista mutável
        List<MexilhaoEntry> listaMutavel = new ArrayList<>();
        listaMutavel.add(
                new MexilhaoEntry("Teste 1", 1, 100, 50, 1000, "L", "E", "U", "C", dataTeste));

        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, listaMutavel);

        // Modificamos a lista original após criar o DTO
        listaMutavel.add(
                new MexilhaoEntry("Teste 2", 1, 200, 60, 2000, "L", "E", "U", "C", dataTeste));

        // O DTO não deve ser afetado pela modificação externa
        assertThat(ranking.entries()).hasSize(1);
        assertThat(ranking.totalPlayers()).isEqualTo(1);
    }

    @Test
    void deveRetornarListaImutavel() {
        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, List.of());

        // Tentar adicionar um item diretamente na lista do DTO deve lançar
        // UnsupportedOperationException
        assertThatThrownBy(() -> ranking.entries().add(null))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void deveRetornarStatusDeVazioCorretamente() {
        MexilhaoRanking vazio = new MexilhaoRanking(dataTeste, List.of());
        assertThat(vazio.isEmpty()).isTrue();
        assertThat(vazio.totalPlayers()).isZero();

        MexilhaoEntry entry =
                new MexilhaoEntry("Teste", 1, 100, 50, 1000, "L", "E", "U", "C", dataTeste);
        MexilhaoRanking preenchido = new MexilhaoRanking(dataTeste, List.of(entry));

        assertThat(preenchido.isEmpty()).isFalse();
        assertThat(preenchido.totalPlayers()).isEqualTo(1);
    }
}
