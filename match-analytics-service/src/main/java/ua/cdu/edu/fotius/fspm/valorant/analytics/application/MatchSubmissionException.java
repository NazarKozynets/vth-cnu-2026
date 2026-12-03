package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

public class MatchSubmissionException extends RuntimeException {
    private final int statusCode;

    public MatchSubmissionException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public int statusCode() {
        return statusCode;
    }
}
