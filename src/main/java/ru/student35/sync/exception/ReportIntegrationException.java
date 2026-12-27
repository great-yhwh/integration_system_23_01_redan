package ru.student35.sync.exception;

/** Ошибки формирования/доставки отчёта (Поток Б)*/
public class ReportIntegrationException extends IntegrationException {
    public ReportIntegrationException(String message) { super(message); }
    public ReportIntegrationException(String message, Throwable cause) { super(message, cause); }
}