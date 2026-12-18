package net.ddns.adambravo79.tmill.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import net.ddns.adambravo79.tmill.model.MexilhaoEntry;

@Repository
@RequiredArgsConstructor
public class MexilhaoEntryRepository {

    private final JdbcTemplate jdbc;

    private static final RowMapper<MexilhaoEntry> MAPPER =
            (rs, i) ->
                    new MexilhaoEntry(
                            rs.getString("player_name"),
                            rs.getInt("round"),
                            rs.getInt("points"),
                            rs.getInt("depth_meters"),
                            rs.getString("layer"),
                            rs.getString("emojis"),
                            rs.getString("share_url"),
                            rs.getString("share_code"),
                            rs.getObject("played_at", LocalDate.class));

    public List<MexilhaoEntry> findRankingByDate(long chatId, LocalDate date) {
        String sql =
                """
                SELECT * FROM mexlhao_entries
                WHERE chat_id = ? AND played_at = ?
                ORDER BY points DESC, depth_meters DESC, player_name ASC
                """;
        return jdbc.query(sql, MAPPER, chatId, date);
    }

    public List<MexilhaoEntry> findRankingByPeriod(
            long chatId, LocalDate startDate, LocalDate endDate) {
        String sql =
                """
                SELECT * FROM mexlhao_entries
                WHERE chat_id = ? AND played_at >= ? AND played_at <= ?
                ORDER BY points DESC, depth_meters DESC, player_name ASC
                """;
        return jdbc.query(sql, MAPPER, chatId, startDate, endDate);
    }

    public List<LocalDate> distinctDates(long chatId, int limit) {
        String sql =
                """
                SELECT DISTINCT played_at FROM mexlhao_entries
                WHERE chat_id = ? ORDER BY played_at DESC LIMIT ?
                """;
        return jdbc.query(
                sql, (rs, i) -> rs.getObject("played_at", LocalDate.class), chatId, limit);
    }

    @Transactional
    public boolean save(Long chatId, MexilhaoEntry entry) {
        String sql =
                """
                INSERT INTO mexlhao_entries
                  (chat_id, player_name, round, points,
                   depth_meters, layer, emojis, share_url, share_code, played_at)
                VALUES (?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT (chat_id, player_name, played_at) DO NOTHING
                """;
        int rows =
                jdbc.update(
                        sql,
                        chatId,
                        entry.playerName(),
                        entry.round(),
                        entry.points(),
                        entry.depthMeters(),
                        entry.layer(),
                        entry.emojis(),
                        entry.shareUrl(),
                        entry.shareCode(),
                        entry.playedAt());
        return rows > 0;
    }
}
