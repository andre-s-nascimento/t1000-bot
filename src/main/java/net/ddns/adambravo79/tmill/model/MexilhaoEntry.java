package net.ddns.adambravo79.tmill.model;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MexilhaoEntry(
        String playerName,
        int round,
        int points,
        int percentile,
        int depthMeters,
        String layer,
        String emojis,
        String shareUrl,
        String shareCode,
        LocalDate playedAt) {

    public MexilhaoEntry {
        if (playerName == null || playerName.isBlank()) {
            throw new IllegalArgumentException("playerName obrigatório");
        }
        playerName = playerName.strip();
        if (playerName.length() > 64) {
            playerName = playerName.substring(0, 64);
        }
        if (points < 0) throw new IllegalArgumentException("points inválido: " + points);
        if (percentile < 0 || percentile > 100)
            throw new IllegalArgumentException("percentile inválido: " + percentile);
        if (depthMeters < 0)
            throw new IllegalArgumentException("depthMeters inválido: " + depthMeters);
        if (playedAt == null) playedAt = LocalDate.now();

        layer = layer == null ? "" : layer.strip();
        emojis = emojis == null ? "" : emojis;
        shareUrl = shareUrl == null ? "" : shareUrl;
        shareCode = shareCode == null ? "" : shareCode;
    }

    /** Profundidade formatada em pt-BR: 2.650 m. */
    public String displayDepth() {
        return "%,d m".formatted(depthMeters).replace(',', '.');
    }

    /** Percentil invertido: 74 vira top 26%. */
    public int topPercent() {
        return 100 - percentile;
    }

    /**
     * Regra do jogo: a profundidade em metros é sempre 10x a pontuação.
     * Se o parser não conseguiu extrair os metros (ou extraiu 0),
     * este método corrige o valor.
     */
    public MexilhaoEntry withFixedDepth() {
        if (this.depthMeters > 0) return this; // Já está correto

        int correctedDepth = this.points * 10;
        return new MexilhaoEntry(
                playerName,
                round,
                points,
                percentile,
                correctedDepth,
                layer,
                emojis,
                shareUrl,
                shareCode,
                playedAt);
    }
}
