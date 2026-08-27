package ra.demo.dto;

public record AuditApiResponse(
    String postOfficeCode,
    int totalDelayedOrders,
    String reportFilePath,
    String archiveStatus,
    long executionTimeMs,
    String aiSummary
) {}
