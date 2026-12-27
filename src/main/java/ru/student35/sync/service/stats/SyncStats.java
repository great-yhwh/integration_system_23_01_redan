package ru.student35.sync.service.stats;

public record SyncStats(int inserted, int updated, int skipped, int deleted,
                        String finishedAt, String error) {
    public static SyncStats empty() {
        return new SyncStats(0, 0, 0, 0, "—", null);
    }
}