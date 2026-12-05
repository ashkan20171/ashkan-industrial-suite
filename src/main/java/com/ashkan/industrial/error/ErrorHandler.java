package com.ashkan.industrial.error;

import java.util.function.Consumer;

public final class ErrorHandler {
    private ErrorHandler() {}
    public static String userMessage(Throwable error){
        if(error instanceof DomainException) return error.getMessage();
        if(error instanceof SecurityException) return "دسترسی به این عملیات مجاز نیست.";
        if(error instanceof java.sql.SQLException) return "خطای پایگاه داده رخ داد.";
        return "خطای غیرمنتظره‌ای رخ داد.";
    }
    public static void handle(Throwable error, Consumer<String> sink){ sink.accept(userMessage(error)); }
}
