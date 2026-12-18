package net.ddns.adambravo79.tmill.telegram.handler;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

import org.springframework.stereotype.Component;

import net.ddns.adambravo79.tmill.dto.MexilhaoRanking;
import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

@Component
public class MexilhaoRankingFormatter {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter DATE_FMT_FULL =
            DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public String format(MexilhaoRanking ranking, String titulo) {
        StringBuilder sb = new StringBuilder();
        sb.append("🦪 <b>").append(titulo).append("</b>\n\n");

        int pos = 1;
        for (MexilhaoEntry e : ranking.entries()) {
            String medal =
                    switch (pos) {
                        case 1 -> "🥇";
                        case 2 -> "🥈";
                        case 3 -> "🥉";
                        default -> "%2d.".formatted(pos);
                    };
            sb.append(medal)
                    .append(' ')
                    .append("<b>")
                    .append(escape(e.playerName()))
                    .append("</b>")
                    .append(" — ")
                    .append(e.points())
                    .append(" pts")
                    .append(" · ")
                    .append(e.displayDepth())
                    .append("\n");
            pos++;
        }
        sb.append("\n<i>").append(ranking.totalPlayers()).append(" mergulhadores</i>");
        return sb.toString();
    }

    public String format(MexilhaoRanking ranking) {
        return format(ranking, "Ranking Mexilhão — " + ranking.date().format(DATE_FMT_FULL));
    }

    /**
     * Gera título para o ranking DIÁRIO.
     */
    public String tituloDiario(LocalDate date) {
        return "Ranking Diário — " + date.format(DATE_FMT_FULL);
    }

    /**
     * Gera título para o ranking SEMANAL (segunda a domingo).
     * @param endDate data final (domingo)
     */
    public String tituloSemanal(LocalDate endDate) {
        LocalDate startDate = endDate.minusDays(6); // segunda
        return String.format(
                "Ranking Semanal — %s a %s", startDate.format(DATE_FMT), endDate.format(DATE_FMT));
    }

    /**
     * Gera título para o ranking MENSAL.
     * @param date qualquer data dentro do mês (ex: último dia ou data atual)
     */
    public String tituloMensal(LocalDate date) {
        Locale ptBr = Locale.of("pt", "BR");
        String mesExtenso = date.getMonth().getDisplayName(TextStyle.FULL, ptBr);
        return String.format("Ranking Mensal — %s/%d", mesExtenso, date.getYear());
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
