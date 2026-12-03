package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.MatchStatistics;

public record SubmitMatchCommand(
        String rosterId, String playerId, String mapName, MatchStatistics statistics) {}
