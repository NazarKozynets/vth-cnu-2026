package ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.rest;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.annotation.*;
import io.micronaut.http.exceptions.HttpStatusException;
import io.micronaut.scheduling.TaskExecutors;
import io.micronaut.scheduling.annotation.ExecuteOn;
import io.micronaut.serde.annotation.Serdeable;

import ua.cdu.edu.fotius.fspm.valorant.analytics.application.MatchApplicationService;
import ua.cdu.edu.fotius.fspm.valorant.analytics.application.MatchSubmissionException;
import ua.cdu.edu.fotius.fspm.valorant.analytics.application.SubmitMatchCommand;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchStatistics;

import java.util.List;
import java.util.Optional;

@Controller("/api/v1/matches")
@ExecuteOn(TaskExecutors.BLOCKING)
public class MatchController {
    private final MatchApplicationService service;

    public MatchController(MatchApplicationService service) {
        this.service = service;
    }

    @Serdeable
    public record MatchSubmissionRequest(
            String rosterId,
            String playerId,
            String mapName,
            boolean isWin,
            int roundMargin,
            int kills,
            int deaths,
            int assists,
            int combatScore,
            boolean isAfk) {}

    @Serdeable
    public record MatchSubmissionResponse(String matchId, int deltaRR, String tierStatus) {}

    @Serdeable
    public record MatchHistoryItemDto(
            String matchId, String mapName, String result, int deltaRR, String tierStatus) {}

    @Post("/submit")
    public MatchSubmissionResponse submitMatch(
            @Body MatchSubmissionRequest request,
            @Header("Authorization") Optional<String> authHeader) {
        String token =
                authHeader
                        .filter(h -> !h.isBlank() && h.startsWith("Bearer "))
                        .orElseThrow(() ->
                                new HttpStatusException(
                                        HttpStatus.UNAUTHORIZED,
                                        "Missing or invalid Bearer token"));
        try {
            var statistics =
                    new MatchStatistics(
                            request.isWin(),
                            request.roundMargin(),
                            request.kills(),
                            request.deaths(),
                            request.assists(),
                            request.combatScore(),
                            request.isAfk());
            var command =
                    new SubmitMatchCommand(
                            request.rosterId(), request.playerId(), request.mapName(), statistics);
            var match = service.submitMatch(command, token);
            return new MatchSubmissionResponse(match.id(), match.deltaRR(), match.tierStatus());
        } catch (MatchSubmissionException e) {
            throw new HttpStatusException(HttpStatus.valueOf(e.statusCode()), e.getMessage());
        } catch (IllegalArgumentException e) {
            throw new HttpStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @Get("/history/{playerId}")
    public HttpResponse<List<MatchHistoryItemDto>> getMatchHistory(String playerId) {
        var history =
                service.getMatchHistory(playerId).stream()
                        .map(item ->
                                new MatchHistoryItemDto(
                                        item.matchId(),
                                        item.mapName(),
                                        item.result(),
                                        item.deltaRR(),
                                        item.tierStatus()))
                        .toList();
        return HttpResponse.ok(history);
    }
}
