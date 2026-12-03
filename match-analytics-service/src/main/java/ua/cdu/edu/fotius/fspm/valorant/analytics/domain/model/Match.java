package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

public record Match(
        String id,
        String rosterId,
        String playerId,
        String mapName,
        MatchStatistics statistics,
        int deltaRR,
        String tierStatus) {
    public Match {
        requireText(id, "Match ID");
        requireText(rosterId, "Roster ID");
        requireText(playerId, "Player ID");
        requireText(mapName, "Map name");
        requireText(tierStatus, "Tier status");
        if (statistics == null) {
            throw new IllegalArgumentException("Match statistics are required");
        }
    }

    public String result() {
        return statistics.isWin() ? "WIN" : "LOSS";
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
    }
}
