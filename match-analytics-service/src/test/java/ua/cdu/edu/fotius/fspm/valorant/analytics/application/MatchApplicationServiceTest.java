package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.*;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.*;

import java.util.ArrayList;
import java.util.List;

class MatchApplicationServiceTest {
    private final List<String> events = new ArrayList<>();
    private final MemoryRepository repository = new MemoryRepository(events);
    private final LocalRoster roster = new LocalRoster(events);
    private final RankCalculatorClient rank =
            request -> {
                events.add("calculateRating");
                return new RankCalculatorClient.RankCalculationResponse(25, "PROMOTED");
            };
    private final MatchApplicationService service =
            new MatchApplicationService(repository, rank, roster);

    private SubmitMatchCommand command() {
        return new SubmitMatchCommand(
                "r-101", "p-001", "Ascent", new MatchStatistics(true, 5, 22, 12, 5, 310, false));
    }

    @Test
    void completedSubmissionIsStoredAndAvailableInHistory() {
        var result = service.submitMatch(command(), "Bearer test");
        assertEquals(List.of("getRoster", "calculateRating", "archiveRoster", "save"), events);
        assertEquals(25, result.deltaRR());
        assertEquals("ARCHIVED", roster.status);
        var history = service.getMatchHistory("p-001");
        assertEquals(1, history.size());
        assertEquals(result.id(), history.getFirst().matchId());
        assertEquals("WIN", history.getFirst().result());
        assertTrue(service.getMatchHistory("p-other").isEmpty());
    }

    @Test
    void draftRosterCannotPersistAMatch() {
        roster.status = "DRAFT";
        var error =
                assertThrows(
                        MatchSubmissionException.class,
                        () -> service.submitMatch(command(), "Bearer test"));
        assertEquals(400, error.statusCode());
        assertTrue(repository.matches.isEmpty());
        assertEquals("DRAFT", roster.status);
    }

    @Test
    void repeatedSubmissionDoesNotCreateAnotherMatch() {
        service.submitMatch(command(), "Bearer test");
        var error =
                assertThrows(
                        MatchSubmissionException.class,
                        () -> service.submitMatch(command(), "Bearer test"));
        assertEquals(409, error.statusCode());
        assertEquals(1, repository.matches.size());
    }

    @Test
    void failedPersistenceCompensatesTheRosterAndLeavesNoHistory() {
        repository.failSave = true;
        var error =
                assertThrows(
                        MatchSubmissionException.class,
                        () -> service.submitMatch(command(), "Bearer test"));
        assertEquals(500, error.statusCode());
        assertEquals("DRAFT", roster.status);
        assertTrue(repository.matches.isEmpty());
    }

    @Test
    void failedArchiveLeavesNoHistory() {
        roster.failArchive = true;
        var error =
                assertThrows(
                        MatchSubmissionException.class,
                        () -> service.submitMatch(command(), "Bearer test"));
        assertEquals(400, error.statusCode());
        assertEquals("LOCKED", roster.status);
        assertTrue(repository.matches.isEmpty());
    }

    @Test
    void failedCompensationStillReportsTheOriginalPersistenceFailure() {
        repository.failSave = true;
        roster.failUnarchive = true;
        var error =
                assertThrows(
                        MatchSubmissionException.class,
                        () -> service.submitMatch(command(), "Bearer test"));
        assertEquals(500, error.statusCode());
        assertTrue(error.getMessage().contains("Database unavailable"));
        assertEquals("ARCHIVED", roster.status);
        assertTrue(repository.matches.isEmpty());
    }

    static class MemoryRepository implements MatchRepository {
        final List<Match> matches = new ArrayList<>();
        final List<String> events;
        boolean failSave;

        MemoryRepository(List<String> events) {
            this.events = events;
        }

        public void save(Match match) {
            events.add("save");
            if (failSave) {
                throw new IllegalStateException("Database unavailable");
            }
            matches.add(match);
        }

        public List<MatchHistoryItem> findHistoryByPlayerId(String playerId) {
            return matches.stream()
                    .filter(m -> m.playerId().equals(playerId))
                    .map(m ->
                            new MatchHistoryItem(
                                    m.id(), m.mapName(), m.result(), m.deltaRR(), m.tierStatus()))
                    .toList();
        }
    }

    static class LocalRoster implements RosterServiceClient {
        final List<String> events;
        String status = "LOCKED";
        boolean failArchive;
        boolean failUnarchive;

        LocalRoster(List<String> events) {
            this.events = events;
        }

        public RosterResponse getRoster(String id, String authorization) {
            events.add("getRoster");
            return new RosterResponse(id, "p-001", "Ascent", status, null, null);
        }

        public void archiveRoster(String id, String authorization) {
            events.add("archiveRoster");
            if (failArchive) {
                throw new IllegalStateException("Roster unavailable");
            }
            status = "ARCHIVED";
        }

        public void unarchiveRoster(String id, String authorization) {
            if (failUnarchive) {
                throw new IllegalStateException("Compensation unavailable");
            }
            status = "DRAFT";
        }
    }
}
