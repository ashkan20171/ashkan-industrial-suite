package com.ashkan.industrial.domain;

import java.util.ArrayList;
import java.util.List;

public record ValidationResult(List<String> errors) {
    public boolean valid() { return errors.isEmpty(); }
    public static ValidationResult of(List<String> errors) { return new ValidationResult(List.copyOf(errors)); }
    public static ValidationResult ok() { return new ValidationResult(List.of()); }
    public static ValidationResult required(String field, String value) {
        List<String> e = new ArrayList<>(); if (value == null || value.isBlank()) e.add(field + " الزامی است"); return of(e);
    }
}
