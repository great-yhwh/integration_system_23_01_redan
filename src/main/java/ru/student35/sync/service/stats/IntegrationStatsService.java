package ru.student35.sync.service.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Хранит результаты последнего прогона синхронизации (CBR)
 * и последней доставки отчёта для отображения на дашборде.
 */
@Service
public class IntegrationStatsService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

    private final AtomicReference<SyncStats> lastSync = new AtomicReference<>(SyncStats.empty());
    private final AtomicReference<ReportStats> lastReport = new AtomicReference<>(ReportStats.empty());
    private final ObjectMapper mapper = new ObjectMapper();

    public void recordSync(int inserted, int updated, int skipped, int deleted) {
        lastSync.set(new SyncStats(inserted, updated, skipped, deleted, now(), null));
    }

    public void recordSyncError(Exception e) {
        SyncStats prev = lastSync.get();
        lastSync.set(new SyncStats(prev.inserted(), prev.updated(), prev.skipped(), prev.deleted(),
                now(), e.getMessage()));
    }

    public void recordReportSuccess(String responseBody, int rows, long bytes) {
        lastReport.set(new ReportStats(true, extractGrade(responseBody), bytes, rows, now(), null));
    }

    public void recordReportError(Exception e, int rows, long bytes) {
        lastReport.set(new ReportStats(false, 0, bytes, rows, now(), e.getMessage()));
    }

    private int extractGrade(String body) {
        try {
            JsonNode node = mapper.readTree(body);
            return node.path("result").asInt(0);
        } catch (Exception e) {
            return 0;
        }
    }

    private String now() {
        return LocalDateTime.now().format(FMT);
    }

    public SyncStats lastSync() { return lastSync.get(); }
    public ReportStats lastReport() { return lastReport.get(); }
}