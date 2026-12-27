package ru.student35.sync.routes;

import org.apache.camel.Exchange;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.http.base.HttpOperationFailedException;
import org.springframework.stereotype.Component;
import ru.student35.sync.exception.AuthIntegrationException;
import ru.student35.sync.exception.ReportIntegrationException;
import ru.student35.sync.model.Part;
import ru.student35.sync.processor.CsvPrepareProcessor;
import ru.student35.sync.repository.PartRepository;
import ru.student35.sync.service.ReportAuthClient;
import ru.student35.sync.service.stats.IntegrationStatsService;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Роут формирования отчёта: MongoDB → CSV → Report API (Поток Б).
 *
 * <ul>
 *   <li><b>Polling Consumer</b> — timer:reportSync</li>
 *   <li><b>Message Translator</b> — CsvPrepareProcessor (Part → CSV)</li>
 *   <li><b>Point-to-Point Channel</b> — direct:generateReport</li>
 * </ul>
 */
@Component
public class ReportRoute extends RouteBuilder {

    private final PartRepository partRepository;
    private final CsvPrepareProcessor csvPrepareProcessor;
    private final ReportAuthClient reportAuthClient;
    private final IntegrationStatsService statsService;

    public ReportRoute(PartRepository partRepository,
                       CsvPrepareProcessor csvPrepareProcessor,
                       ReportAuthClient reportAuthClient,
                       IntegrationStatsService statsService) {
        this.partRepository = partRepository;
        this.csvPrepareProcessor = csvPrepareProcessor;
        this.reportAuthClient = reportAuthClient;
        this.statsService = statsService;
    }

    @Override
    public void configure() {

        onException(AuthIntegrationException.class)
                .handled(true)
                .process(exchange -> {
                    AuthIntegrationException cause =
                            exchange.getProperty(Exchange.EXCEPTION_CAUGHT, AuthIntegrationException.class);
                    statsService.recordReportError(cause,
                            intHeader(exchange, "rowsCount"),
                            longHeader(exchange, "csvBytes"));
                })
                .log("Ошибка авторизации в Report API: ${exception.message}");

        onException(HttpOperationFailedException.class)
                .handled(true)
                .process(exchange -> {
                    Exception cause =
                            exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
                    ReportIntegrationException wrapped = new ReportIntegrationException(
                            "Report API вернул ошибку: " + cause.getMessage(), cause);
                    statsService.recordReportError(wrapped,
                            intHeader(exchange, "rowsCount"),
                            longHeader(exchange, "csvBytes"));
                })
                .log("Ошибка отправки отчёта в Report API: ${exception.message}");

        onException(ReportIntegrationException.class)
                .handled(true)
                .process(exchange -> {
                    ReportIntegrationException cause =
                            exchange.getProperty(Exchange.EXCEPTION_CAUGHT, ReportIntegrationException.class);
                    statsService.recordReportError(cause,
                            intHeader(exchange, "rowsCount"),
                            longHeader(exchange, "csvBytes"));
                })
                .log("Ошибка отправки отчёта в Report API: ${exception.message}");

        onException(Exception.class)
                .handled(true)
                .process(exchange -> {
                    Exception cause =
                            exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
                    statsService.recordReportError(cause,
                            intHeader(exchange, "rowsCount"),
                            longHeader(exchange, "csvBytes"));
                })
                .log("Необработанная ошибка отправки отчёта: ${exception.message}");

        from("direct:generateReport")
                .routeId("generateReport")
                .process(exchange -> {
                    List<Part> parts = partRepository.findAll();
                    exchange.getMessage().setHeader("rowsCount", parts.size());
                    exchange.getMessage().setBody(parts);
                })
                .process(csvPrepareProcessor)
                .bean(reportAuthClient, "addTokenHeader")
                .setHeader(Exchange.HTTP_METHOD, constant("POST"))
                .setHeader(Exchange.CONTENT_TYPE, constant("text/csv"))
                .process(exchange -> {
                    String csv = exchange.getMessage().getBody(String.class);
                    exchange.getMessage().setHeader("csvBytes",
                            (long) csv.getBytes(StandardCharsets.UTF_8).length);
                    log.info("CSV первая строка: {}", csv.split("\n")[0]);
                })
                .to("{{report.api-url}}")
                .process(exchange -> statsService.recordReportSuccess(
                        exchange.getMessage().getBody(String.class),
                        intHeader(exchange, "rowsCount"),
                        longHeader(exchange, "csvBytes")))
                .log("Отчёт отправлен: ${body}");
    }

    private int intHeader(Exchange exchange, String name) {
        Integer value = exchange.getMessage().getHeader(name, Integer.class);
        return value == null ? 0 : value;
    }

    private long longHeader(Exchange exchange, String name) {
        Long value = exchange.getMessage().getHeader(name, Long.class);
        return value == null ? 0L : value;
    }
}