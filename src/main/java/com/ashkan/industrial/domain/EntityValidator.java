package com.ashkan.industrial.domain;

import java.util.ArrayList;
import java.util.List;

public final class EntityValidator {
    private EntityValidator() {}
    public static ValidationResult validateRecord(String entityType, String name) {
        List<String> errors = new ArrayList<>();
        if (entityType == null || entityType.isBlank()) errors.add("نوع موجودیت الزامی است");
        if (name == null || name.isBlank()) errors.add("نام الزامی است");
        if (name != null && name.length() > 200) errors.add("نام نباید بیشتر از 200 کاراکتر باشد");
        return ValidationResult.of(errors);
    }
}
