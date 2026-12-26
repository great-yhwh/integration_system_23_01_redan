package ru.student35.sync.factory;

import ru.student35.sync.model.Part;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class PartTestFactory {

    private static final String DEFAULT_DATE = "2026-09-28T12:35:25.000000000";

    private PartTestFactory() {
    }

    public static Part createActive(String code, String name, String price, int quantity) {
        Part part = new Part();
        part.setSpareCode(code);
        part.setSpareName(name);
        part.setSpareDescription("Description for " + name);
        part.setSpareType("BRAKE");
        part.setSpareStatus("AVAILABLE");
        part.setPrice(new BigDecimal(price));
        part.setQuantity(quantity);
        part.setUpdatedAt(DEFAULT_DATE);
        part.setDeleted(false);
        part.setSyncedAt(LocalDateTime.now());
        return part;
    }

    public static Part createActive(String code, String name) {
        return createActive(code, name, "15.99", 100);
    }

    public static Part createDeleted(String code, String name) {
        Part part = createActive(code, name, "5.00", 0);
        part.setDeleted(true);
        part.setDeletedAt(LocalDateTime.now());
        return part;
    }
}