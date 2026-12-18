package net.ddns.adambravo79.tmill.telegram.handler;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.ddns.adambravo79.tmill.dto.MexilhaoRanking;
import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

class MexilhaoRankingFormatterTest {

    private final MexilhaoRankingFormatter formatter = new MexilhaoRankingFormatter();
    private final LocalDate dataTeste = LocalDate.of(2026, 12, 7);

    @Test
    void format_deveRenderizarTituloCustomizado() {
        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, List.of());
        String resultado = formatter.format(ranking, "Ranking Diário — 07/12");

        assertThat(resultado).startsWith("🦪 <b>Ranking Diário — 07/12</b>");
    }

    @Test
    void format_deveUsarTituloPadraoSeNaoPassado() {
        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, List.of());
        String resultado = formatter.format(ranking);

        assertThat(resultado).startsWith("🦪 <b>Ranking Mexilhão — 07/12/2026</b>");
    }

    @Test
    void format_deveAplicarMedalhasEFormatacao() {
        MexilhaoEntry p1 =
                new MexilhaoEntry("André", 1, 1500, 15000, "L", "E", "U", "C", dataTeste);
        MexilhaoEntry p2 =
                new MexilhaoEntry("Silas", 1, 1200, 12000, "L", "E", "U", "C", dataTeste);
        MexilhaoEntry p3 = new MexilhaoEntry("Tuto", 1, 800, 8000, "L", "E", "U", "C", dataTeste);
        MexilhaoEntry p4 = new MexilhaoEntry("Thaís", 1, 400, 4000, "L", "E", "U", "C", dataTeste);

        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, List.of(p1, p2, p3, p4));
        String resultado = formatter.format(ranking);

        // Pódio
        assertThat(resultado)
                .contains("🥇 <b>André</b> — 1500 pts · 15.000 m")
                .contains("🥈 <b>Silas</b> — 1200 pts · 12.000 m")
                .contains("🥉 <b>Tuto</b> — 800 pts · 8.000 m")

                // Numeração a partir do 4º
                .contains(" 4. <b>Thaís</b> — 400 pts · 4.000 m");
    }

    @Test
    void format_deveEscaparCaracteresHtml() {
        // Nome com caracteres que quebram o HTML
        MexilhaoEntry p1 =
                new MexilhaoEntry(
                        "André <AdamBravo79> & Cia", 1, 100, 1000, "L", "E", "U", "C", dataTeste);
        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, List.of(p1));

        String resultado = formatter.format(ranking);

        // Deve transformar < > e & em entidades HTML
        assertThat(resultado).contains("<b>André &lt;AdamBravo79&gt; &amp; Cia</b>");
    }

    @Test
    void format_deveExibirTotalDeMergulhadores() {
        MexilhaoEntry p1 = new MexilhaoEntry("A", 1, 100, 1000, "L", "E", "U", "C", dataTeste);
        MexilhaoEntry p2 = new MexilhaoEntry("B", 1, 100, 1000, "L", "E", "U", "C", dataTeste);

        MexilhaoRanking ranking = new MexilhaoRanking(dataTeste, List.of(p1, p2));
        String resultado = formatter.format(ranking);

        assertThat(resultado).contains("\n<i>2 mergulhadores</i>");
    }
}
