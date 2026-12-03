package ua.cdu.edu.fotius.fspm.valorant.analytics;

import static org.junit.jupiter.api.Assertions.*;

import io.micronaut.test.extensions.junit5.annotation.MicronautTest;

import jakarta.inject.Inject;

import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.Test;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchStatistics;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;

import java.util.UUID;

@MicronautTest
class JdbiMatchRepositoryTest {
    @Inject MatchRepository repository;

    @Inject Jdbi jdbi;

    @Test
    void secondInsertFailureRollsBackTheMatchRow() {
        String matchId = UUID.randomUUID().toString();
        // player_id is VARCHAR(36): the second INSERT must fail after the first succeeds.
        var match =
                new Match(
                        matchId,
                        "r-rollback",
                        "p".repeat(37),
                        "Ascent",
                        new MatchStatistics(true, 5, 22, 12, 5, 310, false),
                        20,
                        "MAINTAINED");

        assertThrows(Exception.class, () -> repository.save(match));

        int matches =
                jdbi.withHandle(handle ->
                        handle.createQuery("SELECT count(*) FROM matches WHERE id = :id")
                                .bind("id", matchId)
                                .mapTo(Integer.class)
                                .one());
        int players =
                jdbi.withHandle(handle ->
                        handle.createQuery(
                                        "SELECT count(*) FROM match_players WHERE match_id = :id")
                                .bind("id", matchId)
                                .mapTo(Integer.class)
                                .one());
        assertEquals(0, matches);
        assertEquals(0, players);
    }
}
