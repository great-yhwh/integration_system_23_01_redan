package ru.student35.sync.routes;

import org.apache.camel.CamelContext;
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

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционный тест Потока Б: MongoDB → CSV → Report API.
 *
 * <p>Проверяет работу Message Translator и Point-to-Point Channel.</p>
 */
@CamelSpringBootTest
@SpringBootTest
@UseAdviceWith
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("Интеграционное тестирование роута: MongoDB → CSV → Report API")
class ReportRouteTest {

    private static final Logger log = LoggerFactory.getLogger(ReportRouteTest.class);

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
    @DisplayName("Запуск мок-сервера Report API и Аутентификации")
    static void startMock() throws Exception {
        ProcessBuilder pb = new ProcessBuilder("node", "src/test/resources/mocks/report-mock.js");
        pb.redirectErrorStream(true);
        mockProcess = pb.start();
        Thread.sleep(1000);

        assertThat(mockProcess.isAlive())
                .as("Мок-сервер Report API должен успешно запуститься")
                .isTrue();
    }

    @AfterAll
    @DisplayName("Остановка мок-сервера Report API")
    static void stopMock() {
        if (mockProcess != null && mockProcess.isAlive()) {
            mockProcess.destroyForcibly();
        }
    }

    @BeforeEach
    @DisplayName("Изоляция таймеров и сидирование данных в MongoDB")
    void setUp() throws Exception {
        mongoTemplate.dropCollection(Part.class);

        partRepository.saveAll(List.of(
                PartTestFactory.createActive("SPARE-TEST-1", "Active Brake Pad", "10.50", 5),
                PartTestFactory.createDeleted("SPARE-DELETED", "Historic Deleted Part")
        ));

        if (!adviceApplied) {
            AdviceWith.adviceWith(camelContext, "cmsSync", a ->
                    a.replaceFromWith("direct:disabledTimerSync")
            );
            adviceApplied = true;
        }

        if (!camelContext.isStarted()) {
            camelContext.start();
        }
    }


    @Test
    @Order(1)
    @DisplayName("Поток Б: CSV содержит заголовки и активные записи")
    void reportRoute_shouldAuthorizeAndUploadCsv() throws Exception {
        producerTemplate.sendBody("direct:generateReport", null);
        Thread.sleep(500);

        String jsonResponse = fetchLastReportUpload();

        assertThat(jsonResponse)
                .as("Мок должен подтвердить получение CSV")
                .doesNotContain("\"status\":\"no uploads\"");

        assertThat(jsonResponse)
                .as("Запрос обязан содержать Bearer токен авторизации")
                .contains("Bearer mock-jwt-token-grade-5");

        assertThat(jsonResponse)
                .as("По спецификации CSV обязан быть БЕЗ названий колонок в заголовке")
                .doesNotContain("spareCode;spareName");

        assertThat(jsonResponse)
                .as("CSV должен содержать строку данных активной детали с разделителем ';'")
                .contains("SPARE-TEST-1;Active Brake Pad;");

        log.info("Отчёт без заголовков успешно сформирован");
    }

    @Test
    @Order(2)
    @DisplayName("Поток Б: CSV включает удалённые записи (историчность)")
    void reportRoute_shouldIncludeSoftDeletedParts() throws Exception {
        producerTemplate.sendBody("direct:generateReport", null);
        Thread.sleep(500);

        String jsonResponse = fetchLastReportUpload();

        assertThat(jsonResponse)
                .as("В CSV обязательно должна присутствовать удалённая деталь SPARE-DELETED")
                .contains("SPARE-DELETED;Historic Deleted Part;");

        log.info("Историческая запись успешно передана в отчет");
    }

    private String fetchLastReportUpload() throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL("http://localhost:4501/report/last").openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            return sb.toString();
        }
    }
}