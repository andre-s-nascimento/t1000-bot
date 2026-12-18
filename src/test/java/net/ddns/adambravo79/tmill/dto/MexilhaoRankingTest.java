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

    private MexilhaoEntry criarEntry(String jogador, int pontos) {
        return new MexilhaoEntry(jogador, 1, pontos, pontos * 10, "L", "E", "U", "C", dataTeste);
    }

    @Test
    void deveProtegerContraListaNula() {
        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, null);

        assertThat(ranking.entries()).isNotNull().isEmpty();
        assertThat(ranking.isEmpty()).isTrue();
        assertThat(ranking.totalPlayers()).isZero();
    }

    @Test
    void deveCriarCopiaImutavelDaLista() {
        List<MexilhaoEntry> listaMutavel = new ArrayList<>();
        listaMutavel.add(criarEntry("Teste 1", 100));

        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, listaMutavel);

        // Modificamos a lista original após criar o DTO
        listaMutavel.add(criarEntry("Teste 2", 200));

        // O DTO não deve ser afetado pela modificação externa
        assertThat(ranking.entries()).hasSize(1);
        assertThat(ranking.totalPlayers()).isEqualTo(1);
    }

    @Test
    void deveRetornarListaImutavel() {
        // Lista mutável na entrada: o teste só passa se o DTO fizer a proteção,
        // e não porque List.of() já é imutável.
        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, new ArrayList<>());
        List<MexilhaoEntry> entries = ranking.entries();
        MexilhaoEntry novaEntry = criarEntry("Teste", 100);

        // Só o add() fica dentro da lambda (java:S5778)
        assertThatThrownBy(() -> entries.add(novaEntry))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void deveRetornarStatusDeVazioCorretamente() {
        MexilhaoRanking vazio = new MexilhaoRanking(dataTeste, List.of());
        assertThat(vazio.isEmpty()).isTrue();
        assertThat(vazio.totalPlayers()).isZero();

        MexilhaoRanking preenchido =
                new MexilhaoRanking(dataTeste, List.of(criarEntry("Teste", 100)));

        assertThat(preenchido.isEmpty()).isFalse();
        assertThat(preenchido.totalPlayers()).isEqualTo(1);
    }
}
