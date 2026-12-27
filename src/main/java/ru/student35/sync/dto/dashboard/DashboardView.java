package ru.student35.sync.dto.dashboard;

import ru.student35.sync.service.stats.ReportStats;
import ru.student35.sync.service.stats.SyncStats;

import java.math.BigDecimal;
import java.util.Map;

public record DashboardView(
        long totalParts,
        long activeParts,
        long deletedParts,
        double activityRate,
        BigDecimal totalValue,
        Map<String, Long> byType,
        Map<String, Long> byStatus,
        SyncStats lastSync,
        ReportStats lastReport
) {}