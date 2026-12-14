package com.familybudget.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record Budget(Settings settings, List<Member> members, List<Category> categories, List<Entry> entries) {
    public enum Mode {
        COMMON("Общий"), SEPARATE("Раздельный");
        private final String label;
        Mode(String label) { this.label = label; }
        public String toString() { return label; }
    }

    public enum Type {
        INCOME("Доход"), EXPENSE("Расход"), TRANSFER("Перевод");
        private final String label;
        Type(String label) { this.label = label; }
        public String toString() { return label; }
    }

    public record Settings(Mode mode, String currency, BigDecimal opening, boolean currencyLocked) {}
    public record Member(long id, String name, BigDecimal opening) {
        public String toString() { return name; }
    }
    public record Category(long id, String name, Type type, Long parent) {
        public String toString() { return name; }
    }
    public record Party(Long id, String name) {
        public String toString() { return name + (id == null ? " (удалён)" : ""); }
    }
    public record Entry(long id, Type type, BigDecimal amount, LocalDate date, Long category,
                        Party member, Party sender, Party receiver, String comment) {}
    public record Opening(String name, BigDecimal amount) {}
    public Category category(long id) {
        return categories.stream().filter(c -> c.id()==id).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Категория больше не существует."));
    }
    public String categoryPath(Long id) {
        if (id == null) return "";
        Category c = category(id);
        return c.parent()==null ? c.name() : category(c.parent()).name()+" / "+c.name();
    }
}
