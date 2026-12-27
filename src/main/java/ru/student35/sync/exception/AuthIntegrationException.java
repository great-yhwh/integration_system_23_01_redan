package ru.student35.sync.exception;

/** Ошибки получения Bearer-токена*/
public class AuthIntegrationException extends IntegrationException {
    public AuthIntegrationException(String message) { super(message); }
    public AuthIntegrationException(String message, Throwable cause) { super(message, cause); }
}