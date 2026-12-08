/* (c) 2026 | 04/11/2026 */
package net.ddns.adambravo79.tmill.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import net.ddns.adambravo79.tmill.constant.BotMessages;
import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

@Slf4j
@Service
public class MexilhaoParserService {

    private static final ZoneId BRAZIL_ZONE = ZoneId.of(BotMessages.BRAZIL_ZONE);

    // 1. Acha os pontos e o percentual
    private static final Pattern PONTOS_PATTERN =
            Pattern.compile(
                    "(\\d+)\\s*pontos\\s*·\\s*mais fundo que\\s*(\\d+)%", Pattern.UNICODE_CASE);

    // 2. Acha o round
    private static final Pattern ROUND_PATTERN =
            Pattern.compile("Mexilhão\\s*#(\\d+)", Pattern.UNICODE_CASE);

    // 3. Acha a URL e o código
    private static final Pattern URL_PATTERN =
            Pattern.compile("(https://mexilhao\\.io/r/(\\d+)/([\\w-]+))", Pattern.UNICODE_CASE);

    // 4. Acha a profundidade (se vier no preview colado)
    private static final Pattern PROFUNDIDADE_PATTERN =
            Pattern.compile("Desceu\\s*([\\d.]+)\\s*m\\s*\\(([^)]+)\\)", Pattern.UNICODE_CASE);

    // 5. Captura os emojis (bloco de símbolos/emojis)
    // Pega qualquer sequência de emojis que esteja entre a linha de pontos e a frase "Consegue
    // descer"
    private static final Pattern EMOJIS_PATTERN =
            Pattern.compile(
                    "mergulhadores\\s*([^a-zA-Z0-9\\s]+?)\\s*Consegue descer",
                    Pattern.UNICODE_CASE);

    public List<MexilhaoEntry> parse(String rawMessage, LocalDate date, String playerName) {
        List<MexilhaoEntry> entries = new ArrayList<>();
        if (rawMessage == null || rawMessage.isBlank()) {
            return entries;
        }

        // Substitui caracteres invisíveis e normaliza espaços/quebras de linha
        String texto =
                rawMessage
                        .replaceAll("[\\u200B-\\u200D\\uFEFF]", "") // Remove zero-width spaces
                        .replaceAll("\\R+", " ") // Troca quebras por espaço
                        .replaceAll("\\s+", " "); // Colapsa espaços múltiplos

        Matcher mPontos = PONTOS_PATTERN.matcher(texto);
        Matcher mRound = ROUND_PATTERN.matcher(texto);
        Matcher mUrl = URL_PATTERN.matcher(texto);

        // Verifica se encontrou o essencial (Pontos e URL)
        if (mPontos.find() && mUrl.find() && mRound.find()) {
            try {
                int points = Integer.parseInt(mPontos.group(1));
                int percentile = Integer.parseInt(mPontos.group(2));
                int round = Integer.parseInt(mRound.group(1));
                String url = mUrl.group(1);
                String code = mUrl.group(3);

                int depth = 0;
                String layer = "";
                Matcher mProfundidade = PROFUNDIDADE_PATTERN.matcher(texto);
                if (mProfundidade.find()) {
                    depth = Integer.parseInt(mProfundidade.group(1).replace(".", ""));
                    layer = mProfundidade.group(2).strip();
                }

                if (depth == 0) {
                    depth = points * 10;
                }

                String emojis = "";
                Matcher mEmojis = EMOJIS_PATTERN.matcher(texto);
                if (mEmojis.find()) {
                    emojis = mEmojis.group(1).strip();
                } else {
                    // Fallback: Tenta pegar qualquer bloco de emojis que esteja antes da frase
                    // "Consegue descer"
                    Matcher mFallback =
                            Pattern.compile("([^a-zA-Z0-9\\s\\u00C0-\\u017F]+?)\\s*Consegue descer")
                                    .matcher(texto);
                    if (mFallback.find()) {
                        emojis = mFallback.group(1).strip();
                    }
                }

                MexilhaoEntry entry =
                        new MexilhaoEntry(
                                playerName,
                                round,
                                points,
                                percentile,
                                depth,
                                layer,
                                emojis,
                                url,
                                code,
                                date);

                entries.add(entry);

            } catch (RuntimeException ex) {
                log.warn("Erro ao processar dados extraídos do Mexilhão: {}", ex.getMessage());
            }
        }

        return entries;
    }

    public List<MexilhaoEntry> parse(String rawMessage, String playerName) {
        return parse(rawMessage, LocalDate.now(BRAZIL_ZONE), playerName);
    }
}
