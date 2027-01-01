/* (c) 2026 */
package net.ddns.adambravo79.tmill.repository;

import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class OscarBetRepository {

    private final JdbcTemplate jdbc;

    /** Palpites do usuário na edição, no formato {@code categoryId -> indicado}. */
    public Map<String, String> findByUser(long userId, int year) {
        Map<String, String> bets = new HashMap<>();
        RowCallbackHandler collect =
                rs -> bets.put(rs.getString("category_id"), rs.getString("nominee"));
        jdbc.query(
                "SELECT category_id, nominee FROM oscar_bets WHERE user_id = ? AND year = ?",
                collect,
                userId,
                year);
        return bets;
    }

    public void save(long userId, String userName, int year, String categoryId, String nominee) {
        String sql =
                """
                INSERT INTO oscar_bets (user_id, user_name, year, category_id, nominee)
                VALUES (?,?,?,?,?)
                ON CONFLICT (user_id, year, category_id) DO UPDATE
                SET nominee = EXCLUDED.nominee,
                    user_name = EXCLUDED.user_name,
                    updated_at = NOW()
                """;
        jdbc.update(sql, userId, userName, year, categoryId, nominee);
    }
}
