/* (c) 2026 | 04/11/2026 */
package net.ddns.adambravo79.tmill.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.ddns.adambravo79.tmill.constant.BotMessages;
import net.ddns.adambravo79.tmill.dto.MexilhaoRanking;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;
import net.ddns.adambravo79.tmill.telegram.handler.MexilhaoRankingFormatter;

@Slf4j
@Component
@RequiredArgsConstructor
public class MexilhaoRankingScheduler {

    private static final ZoneId BRAZIL_ZONE = ZoneId.of(BotMessages.BRAZIL_ZONE);

    private final MexilhaoRankingService rankingService;
    private final MexilhaoRankingFormatter formatter;
    private final TelegramFacade telegramFacade;

    @Value("${mexilhao.ranking.publish-chat-ids:}")
    private String publishChatIdsRaw;

    @Value("${mexilhao.ranking.enabled:false}")
    private boolean enabled;

    private List<Long> publishChatIds = Collections.emptyList();

    @SuppressWarnings("null")
    @PostConstruct
    public void init() {
        if (publishChatIdsRaw != null && !publishChatIdsRaw.isBlank()) {
            publishChatIds =
                    Arrays.stream(publishChatIdsRaw.split(","))
                            .map(String::trim)
                            .filter(s -> !s.isEmpty())
                            .map(Long::parseLong)
                            .toList();
            log.info("🦪 Mexilhão configurado para os chats: {}", publishChatIds);
        }
    }

    // REMOVIDO O DAS 07:00 (Manhã)

    // 🌙 Diário: 19:00
    @Scheduled(cron = "0 0 19 * * *", zone = "America/Sao_Paulo")
    public void publishDailyEvening() {
        publishDaily("Noite");
    }

    // 📅 Semanal: Domingo às 19:00
    @Scheduled(cron = "0 0 19 * * SUN", zone = "America/Sao_Paulo")
    public void publishWeekly() {
        publishPeriod("Semanal", "weekly");
    }

    // 🗓️ Mensal: Dia 1º de cada mês às 12:00
    @Scheduled(cron = "0 0 12 1 * *", zone = "America/Sao_Paulo")
    public void publishMonthly() {
        publishPeriod("Mensal", "monthly");
    }

    public void publishManual(long chatIdOrigem, long chatIdDestino, String tipo) {
        LocalDate hoje = LocalDate.now(BRAZIL_ZONE);
        MexilhaoRanking ranking;

        switch (tipo.toLowerCase()) {
            case "semanal" -> ranking = rankingService.buildWeeklyRanking(chatIdOrigem, hoje);
            case "mensal" -> ranking = rankingService.buildMonthlyRanking(chatIdOrigem, hoje);
            default -> ranking = rankingService.buildDailyRanking(chatIdOrigem, hoje);
        }

        if (ranking.isEmpty()) {
            log.info(
                    "Mexilhão ranking: sem jogadas para chatOrigem={} (tipo={})",
                    chatIdOrigem,
                    tipo);
            return;
        }

        String titulo =
                switch (tipo.toLowerCase()) {
                    case "semanal" -> "Ranking Semanal 🏆";
                    case "mensal" -> "Ranking Mensal 🏆";
                    default ->
                            "Ranking Diário — " + hoje.format(DateTimeFormatter.ofPattern("dd/MM"));
                };

        telegramFacade.enviarMensagemHtml(chatIdDestino, formatter.format(ranking, titulo));
        log.info(
                "Mexilhão ranking enviado manualmente (origem={}, destino={}, tipo={})",
                chatIdOrigem,
                chatIdDestino,
                tipo);
    }

    private void publishDaily(String periodo) {
        if (!enabled || publishChatIds.isEmpty()) return;
        LocalDate hoje = LocalDate.now(BRAZIL_ZONE);

        for (Long chatId : publishChatIds) {
            try {
                MexilhaoRanking ranking = rankingService.buildDailyRanking(chatId, hoje);
                if (!ranking.isEmpty()) {
                    String titulo =
                            String.format(
                                    "Ranking Diário (%s) — %s",
                                    periodo, hoje.format(DateTimeFormatter.ofPattern("dd/MM")));
                    telegramFacade.enviarMensagemHtml(chatId, formatter.format(ranking, titulo));
                }
            } catch (Exception e) {
                log.error("Erro ao enviar ranking diário para chat {}", chatId, e);
            }
        }
    }

    private void publishPeriod(String periodoNome, String tipo) {
        if (!enabled || publishChatIds.isEmpty()) return;
        LocalDate hoje = LocalDate.now(BRAZIL_ZONE);

        for (Long chatId : publishChatIds) {
            try {
                MexilhaoRanking ranking =
                        tipo.equals("weekly")
                                ? rankingService.buildWeeklyRanking(chatId, hoje)
                                : rankingService.buildMonthlyRanking(chatId, hoje);

                if (!ranking.isEmpty()) {
                    String titulo = "Ranking " + periodoNome + " 🏆";
                    telegramFacade.enviarMensagemHtml(chatId, formatter.format(ranking, titulo));
                }
            } catch (Exception e) {
                log.error("Erro ao enviar ranking {} para chat {}", periodoNome, chatId, e);
            }
        }
    }
}
