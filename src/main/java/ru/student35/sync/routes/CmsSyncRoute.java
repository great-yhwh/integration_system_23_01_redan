package ru.student35.sync.routes;

import org.apache.camel.Exchange;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;
import ru.student35.sync.processor.SpareToPartTranslator;
import ru.student35.sync.processor.SyncProcessor;
import ru.student35.sync.service.CmsClient;
import ru.student35.sync.service.stats.IntegrationStatsService;

/**
 * Роут синхронизации CMS → MongoDB (Поток А).
 *
 * <ul>
 *   <li><b>Polling Consumer</b> — timer инициирует опрос CMS</li>
 *   <li><b>Document Message</b> — CMS возвращает JSON</li>
 *   <li><b>Point-to-Point Channel</b> — каналы с одним получателем</li>
 *   <li><b>Message Translator</b> — SpareToPartTranslator</li>
 *   <li><b>Content-Based Router</b> — SyncProcessor</li>
 * </ul>
 *
 * <p>Timer → HTTP → Translator → MongoDB</p>
 */
@Component
public class CmsSyncRoute extends RouteBuilder {

    private final CmsClient cmsClient;
    private final SpareToPartTranslator translator;
    private final SyncProcessor syncProcessor;
    private final IntegrationStatsService statsService;

    public CmsSyncRoute(CmsClient cmsClient,
                        SpareToPartTranslator translator,
                        SyncProcessor syncProcessor,
                        IntegrationStatsService statsService) {
        this.cmsClient = cmsClient;
        this.translator = translator;
        this.syncProcessor = syncProcessor;
        this.statsService = statsService;
    }

    @Override
    public void configure() {

        onException(Exception.class)
                .handled(true)
                .process(exchange -> {
                    Exception cause = exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
                    statsService.recordSyncError(cause);
                })
                .log("Ошибка синхронизации CMS: ${exception.message}");

        from("timer:cmsSync?period={{sync.interval}}")
                .routeId("cmsSync")
                .log("=== Запуск синхронизации ===")
                .to("direct:syncCms")
                .to("direct:generateReport");

        from("direct:syncCms")
                .routeId("syncCms")
                .bean(cmsClient, "fetchAllSpares")
                .log("Получено из CMS: ${body.size()} записей")
                .process(translator)
                .process(syncProcessor)
                .process(exchange -> statsService.recordSync(
                        intHeader(exchange, "inserted"),
                        intHeader(exchange, "updated"),
                        intHeader(exchange, "skipped"),
                        intHeader(exchange, "deleted")))
                .log("CBR результат: +${header.inserted} ~${header.updated} " +
                        "=${header.skipped} -${header.deleted}");
    }

    private int intHeader(Exchange exchange, String name) {
        Integer value = exchange.getMessage().getHeader(name, Integer.class);
        return value == null ? 0 : value;
    }
}