/* (c) 2026 | 04/11/2026 */
package net.ddns.adambravo79.tmill.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.ddns.adambravo79.tmill.constant.BotMessages;
import net.ddns.adambravo79.tmill.dto.MexilhaoRanking;
import net.ddns.adambravo79.tmill.model.MexilhaoEntry;
import net.ddns.adambravo79.tmill.repository.MexilhaoEntryRepository;

@Slf4j
@Service
@RequiredArgsConstructor
public class MexilhaoRankingService {

    private static final ZoneId BRAZIL_ZONE = ZoneId.of(BotMessages.BRAZIL_ZONE);

    private final MexilhaoEntryRepository repo;
    private final MexilhaoParserService parser;

    public boolean ingest(long chatId, String rawMessage, String fallbackPlayer) {
        List<MexilhaoEntry> parsed =
                parser.parse(rawMessage, LocalDate.now(BRAZIL_ZONE), fallbackPlayer);
        if (parsed.isEmpty()) return false; // Não reconheceu o texto

        // Pega a primeira entrada (já que só pode ter uma por dia)
        MexilhaoEntry entry = parsed.get(0);

        boolean saved = repo.save(chatId, entry);
        if (saved) {
            log.info("🦪 Mexilhão: jogada de {} salva (chat={}).", entry.playerName(), chatId);
        } else {
            log.info("🦪 Mexilhão: {} já jogou hoje (chat={}).", entry.playerName(), chatId);
        }

        return saved;
    }

    public MexilhaoRanking buildDailyRanking(long chatId, LocalDate date) {
        List<MexilhaoEntry> entries = repo.findRankingByDate(chatId, date);
        return new MexilhaoRanking(date, getBestPlayerEntries(entries));
    }

    public MexilhaoRanking buildWeeklyRanking(long chatId, LocalDate endDate) {
        LocalDate startDate = endDate.minusDays(6); // Ex: Domingo atual - 6 dias (Segunda)
        List<MexilhaoEntry> entries = repo.findRankingByPeriod(chatId, startDate, endDate);
        // Aqui chamamos o novo método que soma
        return new MexilhaoRanking(endDate, getSummedPlayerEntries(entries));
    }

    public MexilhaoRanking buildMonthlyRanking(long chatId, LocalDate endDate) {
        LocalDate startDate = endDate.withDayOfMonth(1); // Primeiro dia do mês
        List<MexilhaoEntry> entries = repo.findRankingByPeriod(chatId, startDate, endDate);
        // Aqui chamamos o novo método que soma
        return new MexilhaoRanking(endDate, getSummedPlayerEntries(entries));
    }

    /**
     * Para o ranking DIÁRIO, mantemos a regra de pegar a melhor jogada do dia.
     */
    private List<MexilhaoEntry> getBestPlayerEntries(List<MexilhaoEntry> entries) {
        Map<String, MexilhaoEntry> best = new java.util.LinkedHashMap<>();
        for (MexilhaoEntry e : entries) {
            best.merge(e.playerName(), e, (a, b) -> a.points() >= b.points() ? a : b);
        }
        return new ArrayList<>(best.values());
    }

    /**
     * 🆕 Para o ranking SEMANAL e MENSAL, vamos SOMAR os pontos.
     */
    @SuppressWarnings("null")
    private List<MexilhaoEntry> getSummedPlayerEntries(List<MexilhaoEntry> entries) {
        // Agrupa por jogador
        @SuppressWarnings("null")
        Map<String, List<MexilhaoEntry>> byPlayer =
                entries.stream().collect(Collectors.groupingBy(MexilhaoEntry::playerName));

        List<MexilhaoEntry> summedEntries = new ArrayList<>();

        for (Map.Entry<String, List<MexilhaoEntry>> group : byPlayer.entrySet()) {
            String playerName = group.getKey();
            List<MexilhaoEntry> playerPlays = group.getValue();

            // Soma os pontos e as profundidades
            @SuppressWarnings("null")
            int totalPoints = playerPlays.stream().mapToInt(MexilhaoEntry::points).sum();

            // Pega a maior pontuação (percentil) que ele atingiu no período
            @SuppressWarnings("null")
            int bestPercentile =
                    playerPlays.stream().mapToInt(MexilhaoEntry::percentile).max().orElse(0);

            // Pega os dados da última jogada (para manter o emoji e a URL)
            MexilhaoEntry lastPlay = playerPlays.get(playerPlays.size() - 1);

            // Como a regra do jogo é pontos * 10 = metros, nós recalculamos a profundidade
            // com base na soma dos pontos para manter o padrão do jogo.
            int finalDepth = totalPoints * 10;

            summedEntries.add(
                    new MexilhaoEntry(
                            playerName,
                            lastPlay.round(),
                            totalPoints,
                            bestPercentile,
                            finalDepth,
                            lastPlay.layer(),
                            lastPlay.emojis(),
                            lastPlay.shareUrl(),
                            lastPlay.shareCode(),
                            lastPlay.playedAt()));
        }

        // Ordena do maior pontuador para o menor
        summedEntries.sort(Comparator.comparingInt(MexilhaoEntry::points).reversed());
        return summedEntries;
    }
}
