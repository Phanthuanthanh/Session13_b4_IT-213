package ra.demo.dto;

public record ArchiveResponse(
    String archiveFilePath,
    int filesArchivedCount,
    long freedSpaceBytes,
    String status
) {}
