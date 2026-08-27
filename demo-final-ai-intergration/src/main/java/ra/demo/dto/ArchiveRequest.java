package ra.demo.dto;

public record ArchiveRequest(
    String logDirectoryPath,
    String archiveZipName
) {}
