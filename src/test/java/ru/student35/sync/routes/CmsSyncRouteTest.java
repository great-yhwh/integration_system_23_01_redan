package ru.student35.sync.routes;

import org.apache.camel.CamelContext;
import org.apache.camel.Exchange;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.builder.AdviceWith;
import org.apache.camel.test.spring.junit5.CamelSpringBootTest;
import org.apache.camel.test.spring.junit5.UseAdviceWith;
import org.junit.jupiter.api.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;
import ru.student35.sync.factory.PartTestFactory;
import ru.student35.sync.model.Part;
import ru.student35.sync.repository.PartRepository;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционный тест Content-Based Router в роуте.
 *
 * <p>Проверяет все 4 ветки маршрутизации:</p>
 * <ul>
 *   <li>INSERT — новая деталь</li>
 *   <li>SKIP — неизменная деталь</li>
 *   <li>UPDATE — изменённая дата</li>
 *   <li>SOFT DELETE — деталь отсутствует в CMS</li>
 * </ul>
 */
@CamelSpringBootTest
@SpringBootTest
@UseAdviceWith
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("Интеграционное тестирование роута: CMS → MongoDB")
class CmsSyncRouteTest {

    private static final Logger log = LoggerFactory.getLogger(CmsSyncRouteTest.class);

    private static final int TOTAL_CMS_RECORDS = 50;

    private static Process mockProcess;
    private static boolean adviceApplied = false;

    @Autowired
    private CamelContext camelContext;

    @Autowired
    private ProducerTemplate producerTemplate;

    @Autowired
    private PartRepository partRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeAll
    @DisplayName("Запуск мок-сервера CMS")
    static void startMock() throws Exception {
        ProcessBuilder pb = new ProcessBuilder("node", "src/test/resources/mocks/cms-mock.js");
        pb.redirectErrorStream(true);
        mockProcess = pb.start();
        Thread.sleep(1000);

        assertThat(mockProcess.isAlive())
                .as("Мок-сервер CMS должен успешно запуститься")
                .isTrue();
    }

    @AfterAll
    @DisplayName("Остановка мок-сервера CMS")
    static void stopMock() {
        if (mockProcess != null && mockProcess.isAlive()) {
            mockProcess.destroyForcibly();
        }
    }

    @BeforeEach
    @DisplayName("Очистка БД и подготовка роута")
    void setUp() throws Exception {
        mongoTemplate.dropCollection(Part.class);

        if (!adviceApplied) {
            AdviceWith.adviceWith(camelContext, "cmsSync", a -> {
                a.replaceFromWith("direct:triggerSync");
                a.weaveByToUri("direct:generateReport").replace().to("mock:ignoreReport");
            });
            adviceApplied = true;
        }

        if (!camelContext.isStarted()) {
            camelContext.start();
        }
    }

    @Test
    @Order(1)
    @DisplayName("CBR → INSERT: первый запуск, все записи новые")
    void firstRun_shouldInsertAll() {
        Exchange exchange = producerTemplate.send("direct:triggerSync", e -> {});

        long count = partRepository.count();
        assertThat(count).isEqualTo(TOTAL_CMS_RECORDS);

        Integer inserted = exchange.getMessage().getHeader("inserted", Integer.class);
        if (inserted != null) {
            assertThat(inserted).isEqualTo(TOTAL_CMS_RECORDS);
        }

        Part first = partRepository.findBySpareCode("SPARE-1").orElseThrow();
        assertThat(first.isDeleted()).isFalse();
        assertThat(first.getSyncedAt()).isNotNull();

        log.info("CBR → INSERT: {} записей сохранено", count);
    }

    @Test
    @Order(2)
    @DisplayName("CBR → SKIP: второй запуск, данные не изменились")
    void secondRun_shouldSkipAll() {
        producerTemplate.sendBody("direct:triggerSync", null);
        Part before = partRepository.findBySpareCode("SPARE-1").orElseThrow();
        LocalDateTime syncedAtBefore = before.getSyncedAt();

        Exchange exchange = producerTemplate.send("direct:triggerSync", e -> {});

        assertThat(partRepository.count()).isEqualTo(TOTAL_CMS_RECORDS);

        Integer skipped = exchange.getMessage().getHeader("skipped", Integer.class);
        if (skipped != null) {
            assertThat(skipped).isEqualTo(TOTAL_CMS_RECORDS);
        }

        Part after = partRepository.findBySpareCode("SPARE-1").orElseThrow();
        assertThat(after.getSyncedAt()).isEqualTo(syncedAtBefore);

        log.info("CBR → SKIP: записи пропущены без изменений");
    }

    @Test
    @Order(3)
    @DisplayName("CBR → UPDATE: изменён updatedAt в CMS")
    void changedDate_shouldUpdate() {
        producerTemplate.sendBody("direct:triggerSync", null);

        String staleDate = "2020-01-01T00:00:00.000000000";
        Part part = partRepository.findBySpareCode("SPARE-1").orElseThrow();
        part.setUpdatedAt(staleDate);
        partRepository.save(part);

        producerTemplate.sendBody("direct:triggerSync", null);

        Part updated = partRepository.findBySpareCode("SPARE-1").orElseThrow();
        assertThat(updated.getUpdatedAt()).isNotEqualTo(staleDate);

        log.info("CBR → UPDATE: запись успешно обновлена до актуальной даты");
    }

    @Test
    @Order(4)
    @DisplayName("CBR → SOFT DELETE: деталь в Mongo, но нет в CMS")
    void missingInCms_shouldSoftDelete() {
        partRepository.save(PartTestFactory.createActive("EXTRA-999", "Ghost Part"));

        producerTemplate.sendBody("direct:triggerSync", null);

        Part deleted = partRepository.findBySpareCode("EXTRA-999").orElseThrow();
        assertThat(deleted.isDeleted()).isTrue();
        assertThat(deleted.getDeletedAt()).isNotNull();

        assertThat(partRepository.findByIsDeletedFalse()).hasSize(TOTAL_CMS_RECORDS);

        log.info("CBR → SOFT DELETE: деталь EXTRA-999 помечена как удалённая");
    }
}