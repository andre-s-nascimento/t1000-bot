package net.ddns.adambravo79.tmill.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import net.ddns.adambravo79.tmill.dto.MexilhaoRanking;
import net.ddns.adambravo79.tmill.model.MexilhaoEntry;
import net.ddns.adambravo79.tmill.repository.MexilhaoEntryRepository;

@ExtendWith(MockitoExtension.class)
class MexilhaoRankingServiceTest {

    @Mock private MexilhaoEntryRepository repo;

    @Mock private MexilhaoParserService parser;

    @InjectMocks private MexilhaoRankingService service;

    private final LocalDate hoje = LocalDate.of(2026, 12, 7);

    private MexilhaoEntry createEntry(String name, int points, int depth, int percentile) {
        return new MexilhaoEntry(name, 1, points, percentile, depth, "L", "E", "U", "C", hoje);
    }

    @Test
    void ingest_quandoParserFalha_retornaFalse() {
        when(parser.parse(anyString(), any(LocalDate.class), anyString())).thenReturn(List.of());
        boolean result = service.ingest(1L, "texto", "nome");
        assertThat(result).isFalse();
    }

    @Test
    void ingest_quandoSalvaComSucesso_retornaTrue() {
        MexilhaoEntry entry = createEntry("Teste", 100, 1000, 50);
        when(parser.parse(anyString(), any(LocalDate.class), anyString()))
                .thenReturn(List.of(entry));
        when(repo.save(eq(1L), any(MexilhaoEntry.class))).thenReturn(true);

        boolean result = service.ingest(1L, "texto", "nome");
        assertThat(result).isTrue();
    }

    @Test
    void ingest_quandoJaJogouHoje_retornaFalse() {
        MexilhaoEntry entry = createEntry("Teste", 100, 1000, 50);
        when(parser.parse(anyString(), any(LocalDate.class), anyString()))
                .thenReturn(List.of(entry));
        when(repo.save(eq(1L), any(MexilhaoEntry.class)))
                .thenReturn(false); // Simula a constraint do banco

        boolean result = service.ingest(1L, "texto", "nome");
        assertThat(result).isFalse();
    }

    @Test
    void buildDailyRanking_pegaMelhorJogadaPorJogador() {
        // O jogador A jogou 2 vezes no mesmo dia (simulando dados legados que burlaram a regra)
        MexilhaoEntry a1 = createEntry("A", 100, 1000, 50);
        MexilhaoEntry a2 = createEntry("A", 200, 2000, 60); // Melhor jogada (mais pontos)
        MexilhaoEntry b = createEntry("B", 150, 1500, 55);

        when(repo.findRankingByDate(1L, hoje)).thenReturn(List.of(a1, a2, b));

        MexilhaoRanking ranking = service.buildDailyRanking(1L, hoje);

        assertThat(ranking.entries()).hasSize(2);
        // Como não tem sort no diário, a ordem de inserção é mantida pelo LinkedHashMap
        assertThat(ranking.entries().get(0).playerName()).isEqualTo("A");
        assertThat(ranking.entries().get(0).points()).isEqualTo(200); // Pegou a melhor
        assertThat(ranking.entries().get(1).playerName()).isEqualTo("B");
    }

    @Test
    void buildWeeklyRanking_somaPontosEDepthDosJogadores() {
        MexilhaoEntry a1 = createEntry("A", 100, 1000, 50);
        MexilhaoEntry a2 = createEntry("A", 200, 2000, 60);
        MexilhaoEntry b = createEntry("B", 150, 1500, 55);

        when(repo.findRankingByPeriod(eq(1L), any(LocalDate.class), eq(hoje)))
                .thenReturn(List.of(a1, a2, b));

        MexilhaoRanking ranking = service.buildWeeklyRanking(1L, hoje);

        assertThat(ranking.entries()).hasSize(2);

        // O jogador A tem 300 pontos (100+200) e deve ficar em primeiro
        assertThat(ranking.entries().get(0).playerName()).isEqualTo("A");
        assertThat(ranking.entries().get(0).points()).isEqualTo(300);
        assertThat(ranking.entries().get(0).depthMeters())
                .isEqualTo(3000); // 300 * 10 (regra do finalDepth)

        // O jogador B tem 150 pontos
        assertThat(ranking.entries().get(1).playerName()).isEqualTo("B");
        assertThat(ranking.entries().get(1).points()).isEqualTo(150);
    }

    @Test
    void buildMonthlyRanking_somaPontosEDepthDosJogadores() {
        MexilhaoEntry a1 = createEntry("A", 100, 1000, 50);
        MexilhaoEntry b1 = createEntry("B", 300, 3000, 80); // B vai ganhar o mensal

        when(repo.findRankingByPeriod(eq(1L), any(LocalDate.class), eq(hoje)))
                .thenReturn(List.of(a1, b1));

        MexilhaoRanking ranking = service.buildMonthlyRanking(1L, hoje);

        assertThat(ranking.entries()).hasSize(2);

        // O jogador B tem mais pontos e deve ficar em primeiro
        assertThat(ranking.entries().get(0).playerName()).isEqualTo("B");
        assertThat(ranking.entries().get(0).points()).isEqualTo(300);
        assertThat(ranking.entries().get(0).depthMeters()).isEqualTo(3000);

        assertThat(ranking.entries().get(1).playerName()).isEqualTo("A");
        assertThat(ranking.entries().get(1).points()).isEqualTo(100);
    }
}
