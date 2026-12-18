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

    // Quantificadores possessivos evitam backtracking super-linear.
    // Só começa no início de uma sequência de dígitos e limita a 9 dígitos
    // (também evita NumberFormatException no parseInt).
    private static final Pattern PONTOS_PATTERN = Pattern.compile("(?<!\\d)(\\d{1,9})\\s++pontos");

    private static final Pattern ROUND_PATTERN =
            Pattern.compile("Mexilhão\\s*#(\\d+)", Pattern.UNICODE_CASE | Pattern.CANON_EQ);

    private static final Pattern URL_PATTERN =
            Pattern.compile("(https://mexilhao\\.io/r/(\\d+)/([\\w-]+))", Pattern.UNICODE_CASE);

    private static final Pattern PROFUNDIDADE_PATTERN =
            Pattern.compile("Desceu\\s*([\\d.]+)\\s*m\\s*\\(([^)]+)\\)", Pattern.UNICODE_CASE);

    // 🔧 FIX S8786: trocado +? (lazy) por + (guloso) — sem backtracking super-linear
    private static final Pattern EMOJIS_PATTERN =
            Pattern.compile(
                    "mergulhadores\\s+([^a-zA-Z0-9\\s]+)\\s+Consegue descer",
                    Pattern.UNICODE_CASE | Pattern.CANON_EQ);

    // Só começa no início da sequência de símbolos e limita o tamanho.
    private static final Pattern EMOJIS_FALLBACK =
            Pattern.compile(
                    "(?<![^a-zA-Z0-9\\s\\u00C0-\\u017F])"
                            + "([^a-zA-Z0-9\\s\\u00C0-\\u017F]{1,50})\\s++Consegue descer");

    public List<MexilhaoEntry> parse(String rawMessage, LocalDate date, String playerName) {
        List<MexilhaoEntry> entries = new ArrayList<>();
        if (rawMessage == null || rawMessage.isBlank()) return entries;

        String texto = normalizar(rawMessage);
        Matcher mPontos = PONTOS_PATTERN.matcher(texto);
        Matcher mRound = ROUND_PATTERN.matcher(texto);
        Matcher mUrl = URL_PATTERN.matcher(texto);

        if (!mPontos.find() || !mUrl.find() || !mRound.find()) {
            return entries;
        }

        try {
            int points = Integer.parseInt(mPontos.group(1));
            int round = Integer.parseInt(mRound.group(1));
            String url = mUrl.group(1);
            String code = mUrl.group(3);
            int depth = extrairDepth(texto, points);
            String layer = extrairLayer(texto);
            String emojis = extrairEmojis(texto);

            entries.add(
                    new MexilhaoEntry(
                            playerName, round, points, depth, layer, emojis, url, code, date));
        } catch (RuntimeException ex) {
            log.warn("Erro ao processar dados extraídos do Mexilhão: {}", ex.getMessage());
        }
        return entries;
    }

    public List<MexilhaoEntry> parse(String rawMessage, String playerName) {
        return parse(rawMessage, LocalDate.now(BRAZIL_ZONE), playerName);
    }

    private String normalizar(String raw) {
        return raw.replaceAll("[\\u200B-\\u200D\\uFEFF]", "")
                .replaceAll("\\R+", " ")
                .replaceAll("\\s+", " ");
    }

    private int extrairDepth(String texto, int points) {
        Matcher m = PROFUNDIDADE_PATTERN.matcher(texto);
        if (m.find()) {
            return Integer.parseInt(m.group(1).replace(".", ""));
        }
        return points * 10;
    }

    private String extrairLayer(String texto) {
        Matcher m = PROFUNDIDADE_PATTERN.matcher(texto);
        if (m.find()) {
            return m.group(2).strip();
        }
        return "";
    }

    private String extrairEmojis(String texto) {
        Matcher m = EMOJIS_PATTERN.matcher(texto);
        if (m.find()) return m.group(1).strip();
        Matcher fb = EMOJIS_FALLBACK.matcher(texto);
        if (fb.find()) return fb.group(1).strip();
        return "";
    }
}
