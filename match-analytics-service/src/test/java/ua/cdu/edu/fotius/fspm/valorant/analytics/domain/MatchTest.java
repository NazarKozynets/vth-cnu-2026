package ua.cdu.edu.fotius.fspm.valorant.analytics.domain;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.Match;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchStatistics;

class MatchTest {
    @Test
    void negativeStatisticsCannotBecomeAMatch() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new MatchStatistics(true, 5, -1, 12, 5, 310, false));
    }

    @Test
    void matchRequiresRosterPlayerAndMap() {
        var stats = new MatchStatistics(true, 5, 22, 12, 5, 310, false);
        assertThrows(
                IllegalArgumentException.class,
                () -> new Match("m-1", "", "p-001", "Ascent", stats, 25, "PROMOTED"));
        assertThrows(
                IllegalArgumentException.class,
                () -> new Match("m-1", "r-101", null, "Ascent", stats, 25, "PROMOTED"));
        assertThrows(
                IllegalArgumentException.class,
                () -> new Match("m-1", "r-101", "p-001", " ", stats, 25, "PROMOTED"));
    }

    @Test
    void resultReflectsTheActualOutcome() {
        var win =
                new Match(
                        "m-1",
                        "r-101",
                        "p-001",
                        "Ascent",
                        new MatchStatistics(true, 5, 22, 12, 5, 310, false),
                        25,
                        "PROMOTED");
        var loss =
                new Match(
                        "m-2",
                        "r-102",
                        "p-001",
                        "Bind",
                        new MatchStatistics(false, -5, 0, 0, 0, 0, false),
                        -20,
                        "MAINTAINED");
        assertEquals("WIN", win.result());
        assertEquals("LOSS", loss.result());
    }
}
