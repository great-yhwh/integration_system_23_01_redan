package ru.student35.sync.exception;

/** Ошибки опроса CMS (Поток А)*/
public class CmsIntegrationException extends IntegrationException {
    public CmsIntegrationException(String message) { super(message); }
    public CmsIntegrationException(String message, Throwable cause) { super(message, cause); }
}