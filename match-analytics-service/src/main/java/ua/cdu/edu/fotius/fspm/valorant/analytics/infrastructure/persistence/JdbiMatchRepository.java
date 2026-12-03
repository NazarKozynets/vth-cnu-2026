package ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.persistence;

import jakarta.inject.Singleton;

import org.jdbi.v3.core.Jdbi;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchHistoryItem;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;

import java.util.List;
import java.util.UUID;

@Singleton
public class JdbiMatchRepository implements MatchRepository {
    private final Jdbi jdbi;

    public JdbiMatchRepository(Jdbi jdbi) {
        this.jdbi = jdbi;
    }

    @Override
    public void save(Match match) {
        jdbi.useTransaction(handle -> {
            handle.createUpdate(
                            "INSERT INTO matches (id, roster_id, map_name, result, round_margin) VALUES (:id, :rid, :map, :res, :margin)")
                    .bind("id", match.id())
                    .bind("rid", match.rosterId())
                    .bind("map", match.mapName())
                    .bind("res", match.statistics().isWin() ? "WIN" : "LOSS")
                    .bind("margin", match.statistics().roundMargin())
                    .execute();

            handle.createUpdate(
                            "INSERT INTO match_players (id, match_id, player_id, kills, deaths, assists, combat_score, delta_rr, tier_status) "
                                    + "VALUES (:id, :mid, :pid, :k, :d, :a, :score, :rr, :tier)")
                    .bind("id", UUID.randomUUID().toString())
                    .bind("mid", match.id())
                    .bind("pid", match.playerId())
                    .bind("k", match.statistics().kills())
                    .bind("d", match.statistics().deaths())
                    .bind("a", match.statistics().assists())
                    .bind("score", match.statistics().combatScore())
                    .bind("rr", match.deltaRR())
                    .bind("tier", match.tierStatus())
                    .execute();
        });
    }

    @Override
    public List<MatchHistoryItem> findHistoryByPlayerId(String playerId) {
        return jdbi.withHandle(handle ->
                handle.createQuery(
                                "SELECT m.id, m.map_name, m.result, mp.delta_rr, mp.tier_status "
                                        + "FROM matches m JOIN match_players mp ON m.id = mp.match_id "
                                        + "WHERE mp.player_id = :pid ORDER BY m.played_at DESC")
                        .bind("pid", playerId)
                        .map((rs, ctx) ->
                                new MatchHistoryItem(
                                        rs.getString("id"),
                                        rs.getString("map_name"),
                                        rs.getString("result"),
                                        rs.getInt("delta_rr"),
                                        rs.getString("tier_status")))
                        .list());
    }
}
