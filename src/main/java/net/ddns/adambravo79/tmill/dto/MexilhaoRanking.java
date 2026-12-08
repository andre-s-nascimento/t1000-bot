/* (c) 2026 | 04/11/2026 */
package net.ddns.adambravo79.tmill.dto;

import java.time.LocalDate;
import java.util.List;

import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

/**
 * Ranking diário consolidado de um chat.
 *
 * @param date data do ranking
 * @param entries jogadores já ordenados (melhor jogada de cada um), na ordem de exibição
 */
public record MexilhaoRanking(LocalDate date, List<MexilhaoEntry> entries) {

    public MexilhaoRanking {
        entries = entries == null ? List.of() : List.copyOf(entries);
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public int totalPlayers() {
        return entries.size();
    }
}
