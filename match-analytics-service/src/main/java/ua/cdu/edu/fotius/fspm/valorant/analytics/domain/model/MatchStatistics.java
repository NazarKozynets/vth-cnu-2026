package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

public record MatchStatistics(
        boolean isWin,
        int roundMargin,
        int kills,
        int deaths,
        int assists,
        int combatScore,
        boolean isAfk) {
    public MatchStatistics {
        if (kills < 0 || deaths < 0 || assists < 0 || combatScore < 0) {
            throw new IllegalArgumentException("Match statistics cannot be negative");
        }
    }
}
