package net.ddns.adambravo79.tmill.service;

import java.time.LocalDate;
import java.time.ZoneId;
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
    private static final String TIPO_WEEKLY = "semanal";
    private static final String TIPO_MONTHLY = "mensal";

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

    @Scheduled(cron = "0 0 19 * * *", zone = "America/Sao_Paulo")
    public void publishDailyEvening() {
        publishDaily();
    }

    @Scheduled(cron = "0 0 19 * * SUN", zone = "America/Sao_Paulo")
    public void publishWeekly() {
        publishPeriod(TIPO_WEEKLY);
    }

    @Scheduled(cron = "0 0 12 1 * *", zone = "America/Sao_Paulo")
    public void publishMonthly() {
        publishPeriod(TIPO_MONTHLY);
    }

    public void publishManual(long chatIdOrigem, long chatIdDestino, String tipo) {
        LocalDate hoje = LocalDate.now(BRAZIL_ZONE);
        MexilhaoRanking ranking;
        String titulo;

        switch (tipo.toLowerCase()) {
            case TIPO_WEEKLY -> {
                ranking = rankingService.buildWeeklyRanking(chatIdOrigem, hoje);
                titulo = formatter.tituloSemanal(hoje);
            }
            case TIPO_MONTHLY -> {
                ranking = rankingService.buildMonthlyRanking(chatIdOrigem, hoje);
                titulo = formatter.tituloMensal(hoje);
            }
            default -> {
                ranking = rankingService.buildDailyRanking(chatIdOrigem, hoje);
                titulo = formatter.tituloDiario(hoje);
            }
        }

        if (ranking.isEmpty()) {
            log.info(
                    "Mexilhão ranking: sem jogadas para chatOrigem={} (tipo={})",
                    chatIdOrigem,
                    tipo);
            return;
        }
        telegramFacade.enviarMensagemHtml(chatIdDestino, formatter.format(ranking, titulo));
        log.info(
                "Mexilhão ranking enviado manualmente (origem={}, destino={}, tipo={})",
                chatIdOrigem,
                chatIdDestino,
                tipo);
    }

    private void publishDaily() {
        if (!enabled || publishChatIds.isEmpty()) return;
        LocalDate hoje = LocalDate.now(BRAZIL_ZONE);
        for (Long chatId : publishChatIds) {
            try {
                MexilhaoRanking ranking = rankingService.buildDailyRanking(chatId, hoje);
                if (!ranking.isEmpty()) {
                    telegramFacade.enviarMensagemHtml(
                            chatId, formatter.format(ranking, formatter.tituloDiario(hoje)));
                }
            } catch (Exception e) {
                log.error("Erro ao enviar ranking diário para chat {}", chatId, e);
            }
        }
    }

    private void publishPeriod(String tipo) {
        if (!enabled || publishChatIds.isEmpty()) return;
        LocalDate hoje = LocalDate.now(BRAZIL_ZONE);
        for (Long chatId : publishChatIds) {
            try {
                MexilhaoRanking ranking =
                        TIPO_WEEKLY.equals(tipo)
                                ? rankingService.buildWeeklyRanking(chatId, hoje)
                                : rankingService.buildMonthlyRanking(chatId, hoje);
                if (!ranking.isEmpty()) {
                    String titulo =
                            TIPO_WEEKLY.equals(tipo)
                                    ? formatter.tituloSemanal(hoje)
                                    : formatter.tituloMensal(hoje);
                    telegramFacade.enviarMensagemHtml(chatId, formatter.format(ranking, titulo));
                }
            } catch (Exception e) {
                log.error("Erro ao enviar ranking {} para chat {}", tipo, chatId, e);
            }
        }
    }
}
