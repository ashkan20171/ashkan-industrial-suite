package com.ashkan.industrial.security;

import java.util.ArrayList;
import java.util.List;

/** Phase 75: centralized enterprise password/session security policy. */
public final class SecurityPolicy {
    public static final int MIN_PASSWORD_LENGTH = 10;
    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final int LOCK_MINUTES = 15;
    public static final int SESSION_HOURS = 8;
    public static final int SESSION_IDLE_MINUTES = 30;
    private SecurityPolicy() {}

    public static List<String> passwordProblems(String password) {
        List<String> problems = new ArrayList<>();
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) problems.add("حداقل ۱۰ کاراکتر");
        if (password == null || password.chars().noneMatch(Character::isUpperCase)) problems.add("حداقل یک حرف بزرگ انگلیسی");
        if (password == null || password.chars().noneMatch(Character::isLowerCase)) problems.add("حداقل یک حرف کوچک انگلیسی");
        if (password == null || password.chars().noneMatch(Character::isDigit)) problems.add("حداقل یک رقم");
        return List.copyOf(problems);
    }

    public static void validatePassword(String password) {
        List<String> problems = passwordProblems(password);
        if (!problems.isEmpty()) throw new IllegalArgumentException("رمز عبور استاندارد امنیتی را ندارد: " + String.join("، ", problems));
    }
}
