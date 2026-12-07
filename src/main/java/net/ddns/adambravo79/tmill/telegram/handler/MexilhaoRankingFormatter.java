/* (c) 2026 | 04/11/2026 */
package net.ddns.adambravo79.tmill.telegram.handler;

import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

import net.ddns.adambravo79.tmill.dto.MexilhaoRanking;
import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

@Component
public class MexilhaoRankingFormatter {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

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
                    .append(" · top ")
                    .append(100 - e.percentile())
                    .append("%\n");
            pos++;
        }
        sb.append("\n<i>").append(ranking.totalPlayers()).append(" mergulhadores</i>");
        return sb.toString();
    }

    // Mantém compatibilidade com outras chamadas que não passam o título
    public String format(MexilhaoRanking ranking) {
        return format(ranking, "Ranking Mexilhão — " + ranking.date().format(DATE_FMT));
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
