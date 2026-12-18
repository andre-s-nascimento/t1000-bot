package net.ddns.adambravo79.tmill.model;

import java.time.LocalDate;
import java.time.ZoneId;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import net.ddns.adambravo79.tmill.constant.BotMessages;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MexilhaoEntry(
        String playerName,
        int round,
        int points,
        int depthMeters,
        String layer,
        String emojis,
        String shareUrl,
        String shareCode,
        LocalDate playedAt) {

    private static final ZoneId BRAZIL_ZONE = ZoneId.of(BotMessages.BRAZIL_ZONE);

    public MexilhaoEntry {
        if (playerName == null || playerName.isBlank()) {
            throw new IllegalArgumentException("playerName obrigatório");
        }
        playerName = playerName.strip();
        if (playerName.length() > 64) {
            playerName = playerName.substring(0, 64);
        }
        if (points < 0) throw new IllegalArgumentException("points inválido: " + points);
        if (depthMeters < 0)
            throw new IllegalArgumentException("depthMeters inválido: " + depthMeters);
        if (playedAt == null) playedAt = LocalDate.now(BRAZIL_ZONE);

        layer = layer == null ? "" : layer.strip();
        emojis = emojis == null ? "" : emojis;
        shareUrl = shareUrl == null ? "" : shareUrl;
        shareCode = shareCode == null ? "" : shareCode;
    }

    public String displayDepth() {
        return "%,d m".formatted(depthMeters).replace(',', '.');
    }

    public MexilhaoEntry withFixedDepth() {
        if (this.depthMeters > 0) return this;
        int correctedDepth = this.points * 10;
        return new MexilhaoEntry(
                playerName,
                round,
                points,
                correctedDepth,
                layer,
                emojis,
                shareUrl,
                shareCode,
                playedAt);
    }
}
