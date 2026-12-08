/* (c) 2026 | 04/11/2026 */
package net.ddns.adambravo79.tmill.telegram.handler;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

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
@SuppressWarnings("java:S3457") // Usamos \n e não %n pois o Telegram exige \n independente do OS
public class MexilhaoHandler extends AbstractCommandHandler {

    private static final String MENSAL = "Mensal";
    private static final String SEMANAL = "Semanal";
    private static final String DIARIO = "Diário";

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
        return PREFIXO_DIARIO;
    }

    @Override
    protected void handleCommand(Update update, String textoNormalizado) {
        long chatId = chatId(update);
        LocalDate hoje = hoje();

        String tipo = DIARIO;
        String prefixoUsado = PREFIXO_DIARIO;

        if (textoNormalizado.startsWith(PREFIXO_SEMANAL)) {
            tipo = SEMANAL;
            prefixoUsado = PREFIXO_SEMANAL;
        } else if (textoNormalizado.startsWith(PREFIXO_MENSAL)) {
            tipo = MENSAL;
            prefixoUsado = PREFIXO_MENSAL;
        }

        String args = argumentoApos(textoNormalizado, prefixoUsado);
        LocalDate dataAlvo = parseData(args, tipo, hoje);

        MexilhaoRanking ranking;
        String titulo;

        switch (tipo) {
            case SEMANAL:
                ranking = rankingService.buildWeeklyRanking(chatId, dataAlvo);
                titulo = "Ranking Semanal 🏆";
                break;
            case MENSAL:
                ranking = rankingService.buildMonthlyRanking(chatId, dataAlvo);
                titulo = "Ranking Mensal 🏆";
                break;
            default:
                ranking = rankingService.buildDailyRanking(chatId, dataAlvo);
                titulo =
                        "Ranking Diário — " + dataAlvo.format(DateTimeFormatter.ofPattern("dd/MM"));
                break;
        }

        if (ranking.isEmpty()) {
            String msg =
                    "🦪 <b>Nenhuma jogada registrada para o ranking "
                            + tipo
                            + " em %s.</b>\n"
                                    .formatted(
                                            dataAlvo.format(
                                                    DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            sendHtml(chatId, msg);
            return;
        }

        sendHtml(chatId, formatter.format(ranking, titulo));
    }

    /**
     * Tradutor de texto para Data.
     * Entende: hoje, ontem, 07/12, 07-12, atual, janeiro, ultimo domingo, proximo domingo.
     */
    private LocalDate parseData(String args, String tipo, LocalDate hoje) {
        if (args == null
                || args.isBlank()
                || args.equalsIgnoreCase("atual")
                || args.equalsIgnoreCase("hoje")) {
            return hoje;
        }

        String a = args.trim().toLowerCase(Locale.ROOT);

        if (a.equals("ontem")) {
            return hoje.minusDays(1);
        }

        if (SEMANAL.equals(tipo)) {
            LocalDate dataSemanal = parseSemanal(a, hoje);
            if (dataSemanal != null) return dataSemanal;
        }

        if (MENSAL.equals(tipo)) {
            LocalDate dataMensal = parseMensal(a, hoje);
            if (dataMensal != null) return dataMensal;
        }

        LocalDate dataExata = parseDataExata(a, hoje);
        if (dataExata != null) return dataExata;

        // Fallback: tenta ler no formato yyyy-MM-dd
        try {
            return LocalDate.parse(a);
        } catch (DateTimeParseException e) {
            log.debug("Data '{}' não reconhecida. Usando hoje.", args);
        }

        return hoje;
    }

    // --- Métodos extraídos para reduzir Complexidade Cognitiva (Sonar S3776) ---

    private LocalDate parseSemanal(String a, LocalDate hoje) {
        if (a.equals("ultimo domingo") || a.equals("último domingo")) {
            return hoje.with(TemporalAdjusters.previous(DayOfWeek.SUNDAY));
        }
        if (a.equals("proximo domingo") || a.equals("próximo domingo")) {
            return hoje.with(TemporalAdjusters.next(DayOfWeek.SUNDAY));
        }
        return null;
    }

    private LocalDate parseMensal(String a, LocalDate hoje) {
        Locale ptBr = Locale.of("pt", "BR"); // Java 19+: substitui new Locale(...)
        for (Month mes : Month.values()) {
            String nomeMes = mes.getDisplayName(TextStyle.FULL, ptBr);
            if (a.equals(nomeMes) || (nomeMes.length() >= 3 && a.equals(nomeMes.substring(0, 3)))) {
                // Assume o ano corrente e pega o último dia do mês escolhido
                return LocalDate.of(hoje.getYear(), mes, 1)
                        .with(TemporalAdjusters.lastDayOfMonth());
            }
        }
        return null;
    }

    private LocalDate parseDataExata(String a, LocalDate hoje) {
        String normalizado = a.replace("-", "/");
        String[] partes = normalizado.split("/");
        if (partes.length == 2) {
            try {
                int dia = Integer.parseInt(partes[0].trim());
                int mes = Integer.parseInt(partes[1].trim());
                return LocalDate.of(hoje.getYear(), mes, dia);
            } catch (Exception ignored) {
                /* cai no fallback */
            }
        }
        return null;
    }
}
