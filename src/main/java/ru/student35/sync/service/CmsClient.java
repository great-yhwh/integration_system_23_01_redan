package ru.student35.sync.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.student35.sync.config.CmsProperties;
import ru.student35.sync.dto.cms.SpareDto;
import ru.student35.sync.exception.CmsIntegrationException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Клиент для получения данных из CMS API с пагинацией и Basic Auth.
 *
 * <p>Используется в роуте через {@code .bean(cmsClient)}.</p>
 */
@Service
public class CmsClient {

    private static final Logger log = LoggerFactory.getLogger(CmsClient.class);

    private final CmsProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public CmsClient(CmsProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newHttpClient();
    }

    /**
     * Загружает все детали из CMS, обходя все страницы пагинации.
     * Вызывается из роута через .bean()
     */
    public List<SpareDto> fetchAllSpares() throws CmsIntegrationException {
        List<SpareDto> all = new ArrayList<>();
        int page = 0;

        while (true) {
            List<SpareDto> pageData = fetchPage(page);
            if (pageData == null || pageData.isEmpty()) {
                break;
            }
            all.addAll(pageData);
            log.info("Страница {}: загружено {} записей", page, pageData.size());
            page++;
        }

        log.info("Загружено {} деталей из CMS ({} страниц)", all.size(), page);
        return all;
    }

    private List<SpareDto> fetchPage(int page) throws CmsIntegrationException {
        String url = String.format("%s/spares?page=%d&size=%d",
                properties.getBaseUrl(), page, properties.getPageSize());

        String credentials = properties.getUsername() + ":" + properties.getPassword();
        String auth = "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes());

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Authorization", auth)
                .GET()
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CmsIntegrationException("Прервано ожидание ответа CMS (страница " + page + ")", e);
        } catch (IOException e) {
            throw new CmsIntegrationException("Сетевая ошибка при обращении к CMS (страница " + page + ")", e);
        }

        if (response.statusCode() != 200) {
            throw new CmsIntegrationException("CMS вернул " + response.statusCode());
        }

        try {
            return objectMapper.readValue(response.body(), new TypeReference<>() {});
        } catch (JsonProcessingException e) {
            throw new CmsIntegrationException("Не удалось распарсить ответ CMS (страница " + page + ")", e);
        }
    }
}