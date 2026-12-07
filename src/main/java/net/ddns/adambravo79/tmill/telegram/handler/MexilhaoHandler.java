/* (c) 2026 | 04/11/2026 */
package net.ddns.adambravo79.tmill.telegram.handler;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.pengrad.telegrambot.model.Update;

import lombok.extern.slf4j.Slf4j;
import net.ddns.adambravo79.tmill.dto.MexilhaoRanking;
import net.ddns.adambravo79.tmill.service.MexilhaoRankingService;
import net.ddns.adambravo79.tmill.telegram.core.GroupAuthorizationService;
import net.ddns.adambravo79.tmill.telegram.core.TelegramFacade;
import net.ddns.adambravo79.tmill.telegram.util.TelegramUtils;

@Slf4j
@Component
public class MexilhaoHandler extends AbstractCommandHandler {

    public static final String PREFIXO_DIARIO = "t1000 ranking diario mexilhao";
    public static final String PREFIXO_SEMANAL = "t1000 ranking semanal mexilhao";
    public static final String PREFIXO_MENSAL = "t1000 ranking mensal mexilhao";

    private final MexilhaoRankingService rankingService;
    private final MexilhaoRankingFormatter formatter;

    public MexilhaoHandler(
            TelegramFacade telegramFacade,
            GroupAuthorizationService authService,
            TelegramUtils utils,
            MexilhaoRankingService rankingService,
            MexilhaoRankingFormatter formatter) {
        super(telegramFacade, authService, utils);
        this.rankingService = rankingService;
        this.formatter = formatter;
    }

    @Override
    public String getPrefixo() {
        // Retornamos o diário como padrão, mas o CommandHandler vai rotear os outros
        return PREFIXO_DIARIO;
    }

    @Override
    protected void handleCommand(Update update, String textoNormalizado) {
        long chatId = chatId(update);
        LocalDate hoje = hoje();

        String tipo = "Diário";
        String prefixoUsado = PREFIXO_DIARIO;

        if (textoNormalizado.startsWith(PREFIXO_SEMANAL)) {
            tipo = "Semanal";
            prefixoUsado = PREFIXO_SEMANAL;
        } else if (textoNormalizado.startsWith(PREFIXO_MENSAL)) {
            tipo = "Mensal";
            prefixoUsado = PREFIXO_MENSAL;
        }

        // Permite passar "ontem" para o diário, por exemplo.
        String args = argumentoApos(textoNormalizado, prefixoUsado);
        LocalDate dataAlvo = parseData(args).orElse(hoje);

        MexilhaoRanking ranking;

        switch (tipo) {
            case "Semanal":
                ranking = rankingService.buildWeeklyRanking(chatId, dataAlvo);
                break;
            case "Mensal":
                ranking = rankingService.buildMonthlyRanking(chatId, dataAlvo);
                break;
            default:
                ranking = rankingService.buildDailyRanking(chatId, dataAlvo);
                break;
        }

        if (ranking.isEmpty()) {
            sendHtml(
                    chatId,
                    "🦪 <b>Nenhuma jogada registrada para o ranking "
                            + tipo
                            + " em %s.</b>\n".formatted(dataAlvo));
            return;
        }

        String titulo;
        if ("Diário".equals(tipo)) {
            titulo = "Ranking Diário — " + dataAlvo.format(DateTimeFormatter.ofPattern("dd/MM"));
        } else {
            titulo = "Ranking " + tipo + " 🏆";
        }

        sendHtml(chatId, formatter.format(ranking, titulo));
    }

    private Optional<LocalDate> parseData(String args) {
        if (args == null || args.isBlank()) {
            return Optional.empty();
        }
        String a = args.trim().toLowerCase();
        switch (a) {
            case "ontem":
                return Optional.of(hoje().minusDays(1));
            case "hoje":
                return Optional.of(hoje());
            default:
                try {
                    return Optional.of(LocalDate.parse(a));
                } catch (Exception ex) {
                    return Optional.empty();
                }
        }
    }
}
