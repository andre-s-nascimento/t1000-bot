package net.ddns.adambravo79.tmill.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

class MexilhaoParserServiceTest {

    private final MexilhaoParserService parser = new MexilhaoParserService();
    private final LocalDate dataTeste = LocalDate.of(2026, 12, 4);

    @Test
    void parse_mensagemCompletaComQuebrasDeLinha_retornaEntrada() {
        String raw =
                """
                🦪 Um em um Mexilhão #14
                280 pontos · mais fundo que 81% dos mergulhadores
                🐟🦑🦑🦐🐟🐟🦑
                Consegue descer mais fundo?
                https://mexilhao.io/r/14/sllcssl?ref=c
                """;

        List<MexilhaoEntry> entries = parser.parse(raw, dataTeste, "André");

        assertThat(entries).hasSize(1);
        MexilhaoEntry entry = entries.get(0);
        assertThat(entry.playerName()).isEqualTo("André");
        assertThat(entry.round()).isEqualTo(14);
        assertThat(entry.points()).isEqualTo(280);
        assertThat(entry.percentile()).isEqualTo(81);
        assertThat(entry.depthMeters()).isEqualTo(2800); // Como não veio no texto, calculou * 10
        assertThat(entry.emojis()).isEqualTo("🐟🦑🦑🦐🐟🐟🦑");
        assertThat(entry.shareCode()).isEqualTo("sllcssl");
    }

    @Test
    void parse_mensagemCorridaDoTelegram_retornaEntrada() {
        // Exatamente como o Telegram entrega: tudo na mesma linha
        String raw =
                "🦪 Um em um Mexilhão #15 255 pontos · mais fundo que 54% dos mergulhadores"
                        + " 🦐⚪🦑🦐🦑🦀🦀 Consegue descer mais fundo?"
                        + " https://mexilhao.io/r/15/cplclkk?ref=c";

        List<MexilhaoEntry> entries = parser.parse(raw, dataTeste, "Silas");

        assertThat(entries).hasSize(1);
        MexilhaoEntry entry = entries.get(0);
        assertThat(entry.playerName()).isEqualTo("Silas");
        assertThat(entry.round()).isEqualTo(15);
        assertThat(entry.points()).isEqualTo(255);
        assertThat(entry.percentile()).isEqualTo(54);
        assertThat(entry.depthMeters()).isEqualTo(2550);
        assertThat(entry.shareCode()).isEqualTo("cplclkk");
    }

    @Test
    void parse_comTextoDePreviewECamada_extraiProfundidadeCorreta() {
        // Mensagem contendo o "Desceu X m (Camada)"
        String raw =
                """
                🦪 Um em um Mexilhão #14
                85 pontos · mais fundo que 1% dos mergulhadores
                🦀❌🦐🦐🐟🦐🦐
                Consegue descer mais fundo?
                https://mexilhao.io/r/14/kxccscc?ref=c
                mexlhao.io
                85 pontos no Mexilhão #14
                Desceu 850 m (Lâmina d'água). Quanto mais rara a resposta, mais fundo.
                """;

        List<MexilhaoEntry> entries = parser.parse(raw, dataTeste, "Tuto");

        assertThat(entries).hasSize(1);
        MexilhaoEntry entry = entries.get(0);
        assertThat(entry.depthMeters()).isEqualTo(850);
        assertThat(entry.layer()).isEqualTo("Lâmina d'água");
    }

    @Test
    void parse_multiplasMensagens_retornaListaCompleta() {
        String raw =
                """
                🦪 Um em um Mexilhão #14
                85 pontos · mais fundo que 1% dos mergulhadores
                🦀❌🦐🦐🐟🦐🦐
                Consegue descer mais fundo?
                https://mexilhao.io/r/14/kxccscc?ref=c

                🦪 Um em um Mexilhão #15
                265 pontos · mais fundo que 74% dos mergulhadores
                🐟🦑🦑🦐🐟🦑🦀
                Consegue descer mais fundo?
                https://mexilhao.io/r/15/sllcslk?ref=c
                """;

        List<MexilhaoEntry> entries = parser.parse(raw, dataTeste, "Multi");

        assertThat(entries).hasSize(2);
        assertThat(entries.get(0).round()).isEqualTo(14);
        assertThat(entries.get(0).points()).isEqualTo(85);
        assertThat(entries.get(1).round()).isEqualTo(15);
        assertThat(entries.get(1).points()).isEqualTo(265);
    }

    @Test
    void parse_textoSemLink_retornaVazio() {
        String raw =
                "🦪 Um em um Mexilhão #14 280 pontos · mais fundo que 81% Consegue descer mais"
                        + " fundo?";
        List<MexilhaoEntry> entries = parser.parse(raw, dataTeste, "Falha");
        assertThat(entries).isEmpty();
    }

    @Test
    void parse_textoCompletamenteInvalido_retornaVazio() {
        String raw = "Bom dia, alguém viu o jogo ontem?";
        List<MexilhaoEntry> entries = parser.parse(raw, dataTeste, "Falha");
        assertThat(entries).isEmpty();
    }

    @Test
    void parse_stringVaziaOuNula_retornaVazio() {
        assertThat(parser.parse("", dataTeste, "Falha")).isEmpty();
        assertThat(parser.parse(null, dataTeste, "Falha")).isEmpty();
    }
}
