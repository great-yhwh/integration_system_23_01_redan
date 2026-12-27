package ru.student35.sync.service.stats;

public record ReportStats(boolean success, int grade, long bytes, int rows,
                          String sentAt, String error) {
    public static ReportStats empty() {
        return new ReportStats(false, 0, 0, 0, "—", null);
    }
}