package ua.cdu.edu.fotius.fspm.valorant.roster;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpStatus;

import org.junit.jupiter.api.Test;

import ua.cdu.edu.fotius.fspm.valorant.roster.domain.exception.DomainException;
import ua.cdu.edu.fotius.fspm.valorant.roster.infrastructure.rest.RosterController;

class RosterConflictTest {
    private final RosterController controller = new RosterController(null, null, null);

    @Test
    void fullRosterIsReportedAsAConflict() {
        var response =
                controller.handleDomainError(
                        HttpRequest.GET("/"),
                        new DomainException("ROSTER_FULL", "Roster cannot exceed 5 members"));
        assertEquals(HttpStatus.CONFLICT, response.status());
        assertEquals("ROSTER_FULL", response.body().code());
    }

    @Test
    void editingLockedRosterIsReportedAsAConflict() {
        var response =
                controller.handleDomainError(
                        HttpRequest.GET("/"),
                        new DomainException(
                                "ROSTER_NOT_IN_DRAFT",
                                "Cannot add agent when roster status is LOCKED"));
        assertEquals(HttpStatus.CONFLICT, response.status());
        assertEquals("ROSTER_NOT_IN_DRAFT", response.body().code());
    }
}
