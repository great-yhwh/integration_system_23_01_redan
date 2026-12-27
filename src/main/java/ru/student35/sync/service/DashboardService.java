package ru.student35.sync.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import ru.student35.sync.dto.dashboard.DashboardView;
import ru.student35.sync.exception.ReportIntegrationException;
import ru.student35.sync.model.Part;
import ru.student35.sync.repository.PartRepository;
import ru.student35.sync.service.stats.IntegrationStatsService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final PartRepository partRepository;
    private final IntegrationStatsService statsService;
    private final ObjectMapper objectMapper;

    public DashboardService(PartRepository partRepository,
                            IntegrationStatsService statsService,
                            ObjectMapper objectMapper) {
        this.partRepository = partRepository;
        this.statsService = statsService;
        this.objectMapper = objectMapper;
    }

    public String buildDashboardJson() {
        List<Part> all = partRepository.findAll();

        long total = all.size();
        long active = all.stream().filter(p -> !p.isDeleted()).count();

        BigDecimal totalValue = all.stream()
                .filter(p -> !p.isDeleted() && p.getPrice() != null)
                .map(p -> p.getPrice().multiply(BigDecimal.valueOf(p.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        DashboardView view = new DashboardView(
                total,
                active,
                total - active,
                total == 0 ? 0.0 : active * 100.0 / total,
                totalValue,
                groupBy(all, "type"),
                groupBy(all, "status"),
                statsService.lastSync(),
                statsService.lastReport());

        try {
            return objectMapper.writeValueAsString(view);
        } catch (JsonProcessingException e) {
            throw new ReportIntegrationException("Не удалось сериализовать данные дашборда", e);
        }
    }

    private Map<String, Long> groupBy(List<Part> parts, String field) {
        return parts.stream().collect(Collectors.groupingBy(
                p -> {
                    String v = "type".equals(field) ? p.getSpareType() : p.getSpareStatus();
                    return v == null || v.isBlank() ? "UNKNOWN" : v;
                },
                TreeMap::new,
                Collectors.counting()));
    }
}