package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import io.micronaut.http.client.exceptions.HttpClientResponseException;

import jakarta.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchHistoryItem;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;

import java.util.List;
import java.util.UUID;

@Singleton
public class MatchApplicationService {
    private static final Logger log = LoggerFactory.getLogger(MatchApplicationService.class);
    private final MatchRepository repository;
    private final RankCalculatorClient rankClient;
    private final RosterServiceClient rosterClient;

    public MatchApplicationService(
            MatchRepository repository,
            RankCalculatorClient rankClient,
            RosterServiceClient rosterClient) {
        this.repository = repository;
        this.rankClient = rankClient;
        this.rosterClient = rosterClient;
    }

    public Match submitMatch(SubmitMatchCommand command, String token) {
        Match pending =
                new Match(
                        UUID.randomUUID().toString(),
                        command.rosterId(),
                        command.playerId(),
                        command.mapName(),
                        command.statistics(),
                        0,
                        "PENDING");
        log.info(
                "POST /matches/submit - rosterId={}, playerId={}, map={}, isWin={}, kills={}, deaths={}, assists={}, combatScore={}",
                command.rosterId(),
                command.playerId(),
                command.mapName(),
                command.statistics().isWin(),
                command.statistics().kills(),
                command.statistics().deaths(),
                command.statistics().assists(),
                command.statistics().combatScore());

        // Check the owning service before calculating or changing anything.
        try {
            var roster = rosterClient.getRoster(command.rosterId(), token);
            if ("ARCHIVED".equals(roster.status())) {
                log.warn(
                        "POST /matches/submit - roster {} is ARCHIVED (already submitted), rejecting",
                        command.rosterId());
                throw new MatchSubmissionException(
                        409, "Match already submitted for roster " + command.rosterId());
            }
            if (!"LOCKED".equals(roster.status())) {
                log.warn(
                        "POST /matches/submit - roster {} is {} (not LOCKED), rejecting",
                        command.rosterId(),
                        roster.status());
                throw new MatchSubmissionException(
                        400,
                        "Roster must be LOCKED before match submission (current status: "
                                + roster.status()
                                + ")");
            }
        } catch (MatchSubmissionException e) {
            throw e;
        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 404) {
                throw new MatchSubmissionException(
                        400, "Roster not found for roster " + command.rosterId());
            }
            throw new MatchSubmissionException(
                    400,
                    "Could not verify roster status for roster "
                            + command.rosterId()
                            + ": "
                            + e.getMessage());
        } catch (Exception e) {
            throw new MatchSubmissionException(
                    400,
                    "Could not verify roster status for roster "
                            + command.rosterId()
                            + ": "
                            + e.getMessage());
        }

        String matchId = pending.id();
        var rankRes =
                rankClient.calculateRating(
                        new RankCalculatorClient.RankCalculationRequest(
                                command.statistics().isWin(),
                                command.statistics().roundMargin(),
                                command.statistics().kills(),
                                command.statistics().deaths(),
                                command.statistics().assists(),
                                command.statistics().combatScore(),
                                command.statistics().isAfk()));
        log.info(
                "POST /matches/submit - rank calc: deltaRR={}, tierStatus={}",
                rankRes.deltaRR(),
                rankRes.tierStatus());

        Match match =
                new Match(
                        matchId,
                        command.rosterId(),
                        command.playerId(),
                        command.mapName(),
                        command.statistics(),
                        rankRes.deltaRR(),
                        rankRes.tierStatus());

        // Archive first so a rejected roster cannot produce a stored match.
        // The services do not share a transaction, so a database failure needs compensation.
        try {
            rosterClient.archiveRoster(command.rosterId(), token);
            log.info("POST /matches/submit - roster {} archived", command.rosterId());
        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 409) {
                log.warn(
                        "POST /matches/submit - roster {} already archived (409), client inconsistent",
                        command.rosterId());
                throw new MatchSubmissionException(
                        409, "Match already submitted for roster " + command.rosterId());
            }
            log.warn(
                    "POST /matches/submit - failed to archive roster {}: {}",
                    command.rosterId(),
                    e.getMessage());
            throw new MatchSubmissionException(
                    400, "Failed to archive roster " + command.rosterId() + ": " + e.getMessage());
        } catch (Exception e) {
            log.warn(
                    "POST /matches/submit - failed to archive roster {}: {}",
                    command.rosterId(),
                    e.getMessage());
            throw new MatchSubmissionException(
                    400, "Failed to archive roster " + command.rosterId() + ": " + e.getMessage());
        }

        try {
            repository.save(match);
        } catch (Exception e) {
            // Restore the roster after the local transaction has rolled back.
            try {
                rosterClient.unarchiveRoster(command.rosterId(), token);
                log.info(
                        "POST /matches/submit - compensated: roster {} unarchived",
                        command.rosterId());
            } catch (Exception ignored) {
                log.warn(
                        "POST /matches/submit - compensation failed for roster {}: {}",
                        command.rosterId(),
                        ignored.getMessage());
            }
            throw new MatchSubmissionException(500, "Failed to persist match: " + e.getMessage());
        }

        log.info("POST /matches/submit - match recorded: matchId={}", matchId);
        return match;
    }

    public List<MatchHistoryItem> getMatchHistory(String playerId) {
        return repository.findHistoryByPlayerId(playerId);
    }
}
