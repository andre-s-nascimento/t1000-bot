package net.ddns.adambravo79.tmill.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    private static final Comparator<MexilhaoEntry> POINTS_DESC =
            (a, b) -> Integer.compare(b.points(), a.points());

    private static final Comparator<MexilhaoEntry> DEPTH_DESC =
            (a, b) -> Integer.compare(b.depthMeters(), a.depthMeters());

    private final MexilhaoEntryRepository repo;
    private final MexilhaoParserService parser;

    public boolean ingest(long chatId, String rawMessage, String fallbackPlayer) {
        List<MexilhaoEntry> parsed =
                parser.parse(rawMessage, LocalDate.now(BRAZIL_ZONE), fallbackPlayer);
        if (parsed.isEmpty()) return false;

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
        return new MexilhaoRanking(
                date, getBestPlayerEntries(repo.findRankingByDate(chatId, date)));
    }

    public MexilhaoRanking buildWeeklyRanking(long chatId, LocalDate endDate) {
        LocalDate startDate = endDate.minusDays(6);
        return new MexilhaoRanking(
                endDate,
                getSummedPlayerEntries(repo.findRankingByPeriod(chatId, startDate, endDate)));
    }

    public MexilhaoRanking buildMonthlyRanking(long chatId, LocalDate endDate) {
        LocalDate startDate = endDate.withDayOfMonth(1);
        return new MexilhaoRanking(
                endDate,
                getSummedPlayerEntries(repo.findRankingByPeriod(chatId, startDate, endDate)));
    }

    private List<MexilhaoEntry> getBestPlayerEntries(List<MexilhaoEntry> entries) {
        Map<String, MexilhaoEntry> best = new LinkedHashMap<>();
        for (MexilhaoEntry e : entries) {
            best.merge(e.playerName(), e, (a, b) -> a.points() >= b.points() ? a : b);
        }
        List<MexilhaoEntry> result = new ArrayList<>(best.values());
        result.sort(POINTS_DESC);
        return result;
    }

    private List<MexilhaoEntry> getSummedPlayerEntries(List<MexilhaoEntry> entries) {
        Map<String, List<MexilhaoEntry>> byPlayer = new LinkedHashMap<>();
        for (MexilhaoEntry e : entries) {
            byPlayer.computeIfAbsent(e.playerName(), k -> new ArrayList<>()).add(e);
        }

        List<MexilhaoEntry> summed = new ArrayList<>();
        for (Map.Entry<String, List<MexilhaoEntry>> group : byPlayer.entrySet()) {
            List<MexilhaoEntry> plays = group.getValue();

            int totalPoints = 0;
            for (MexilhaoEntry play : plays) {
                totalPoints += play.points();
            }
            MexilhaoEntry last = plays.get(plays.size() - 1);
            int finalDepth = totalPoints * 10; // regra do jogo

            summed.add(
                    new MexilhaoEntry(
                            group.getKey(),
                            last.round(),
                            totalPoints,
                            finalDepth,
                            last.layer(),
                            last.emojis(),
                            last.shareUrl(),
                            last.shareCode(),
                            last.playedAt()));
        }

        summed.sort(DEPTH_DESC);
        return summed;
    }
}
