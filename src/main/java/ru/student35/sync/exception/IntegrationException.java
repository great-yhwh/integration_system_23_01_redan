package ru.student35.sync.exception;

/** Базовое исключение интеграционной системы*/
public class IntegrationException extends RuntimeException {
    public IntegrationException(String message) { super(message); }
    public IntegrationException(String message, Throwable cause) { super(message, cause); }
}