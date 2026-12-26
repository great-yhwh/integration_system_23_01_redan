package ru.student35.sync.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import ru.student35.sync.factory.PartTestFactory;
import ru.student35.sync.model.Part;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "camel.main.auto-startup=false")
@ActiveProfiles("test")
@DisplayName("Интеграционное тестирование взаимодействия с бд")
class PartRepositoryTest {

    @Autowired
    private PartRepository partRepository;

    @BeforeEach
    @DisplayName("Очистка базы данных перед каждым тестом")
    void cleanUp() {
        partRepository.deleteAll();
    }

    @Test
    @DisplayName("Сохранение детали и её поиск по коду")
    void testSaveAndFindActivePart() {
        partRepository.save(PartTestFactory.createActive("SP12345", "Brake Pad", "15.99", 100));

        Optional<Part> found = partRepository.findBySpareCode("SP12345");

        assertThat(found)
                .isPresent()
                .hasValueSatisfying(part -> {
                    assertThat(part.getSpareName()).isEqualTo("Brake Pad");
                    assertThat(part.getPrice()).isEqualByComparingTo("15.99");
                    assertThat(part.isDeleted()).isFalse();
                });
    }
    /**
     * Тест: удаленная деталь скрывается из активных, но остается в БД
     * (Пометка на удаление)
     */
    @Test
    @DisplayName("Удаленная деталь остается в БД, но не попадает в выборку активных")
    void testSoftDeleteMechanism() {
        partRepository.save(PartTestFactory.createActive("SP11111", "Active Spark Plug"));
        partRepository.save(PartTestFactory.createDeleted("SP22222", "Deleted Filter"));

        List<Part> activeParts = partRepository.findByIsDeletedFalse();
        Optional<Part> foundDeleted = partRepository.findBySpareCode("SP22222");

        assertThat(activeParts)
                .hasSize(1)
                .extracting(Part::getSpareCode)
                .containsExactly("SP11111");

        assertThat(foundDeleted).isPresent();
        assertThat(foundDeleted.get().isDeleted()).isTrue();
    }

    @Test
    @DisplayName("Повторное сохранение обновляет деталь без создания дубликата")
    void testUpdateExistingPartOnResync() {
        partRepository.save(PartTestFactory.createActive("SP12345", "Brake Pad", "15.99", 100));

        Part existing = partRepository.findBySpareCode("SP12345").orElseThrow();
        existing.setPrice(new BigDecimal("19.99"));
        partRepository.save(existing);

        assertThat(partRepository.findAll()).hasSize(1);

        Part updated = partRepository.findBySpareCode("SP12345").orElseThrow();
        assertThat(updated.getPrice()).isEqualByComparingTo("19.99");
    }
}