package ra.demo.config;

import io.modelcontextprotocol.client.McpSyncClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.mcp.SyncMcpToolCallback;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Description;
import org.springframework.context.annotation.Primary;
import ra.demo.dto.ArchiveRequest;
import ra.demo.dto.ArchiveResponse;

import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Slf4j
@Configuration
public class McpToolRegistryConfig {

    @Bean
    @Description("Nén các file log cũ thành tệp .zip và dọn dẹp giải phóng ổ cứng")
    public Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool() {
        return request -> {
            String dirPath = request.logDirectoryPath();
            String zipName = request.archiveZipName();
            log.info("Bắt đầu thực thi archiveOldLogsTool với logDirectoryPath: {} và archiveZipName: {}", dirPath, zipName);

            if (dirPath == null || dirPath.trim().isEmpty()) {
                log.error("Đường dẫn thư mục log rỗng.");
                return new ArchiveResponse(null, 0, 0, "ERROR: logDirectoryPath không được để trống");
            }
            if (zipName == null || zipName.trim().isEmpty()) {
                log.error("Tên file zip lưu trữ rỗng.");
                return new ArchiveResponse(null, 0, 0, "ERROR: archiveZipName không được để trống");
            }

            File dir = new File(dirPath);
            if (!dir.exists() || !dir.isDirectory()) {
                log.error("Thư mục log không tồn tại hoặc không hợp lệ: {}", dirPath);
                return new ArchiveResponse(null, 0, 0, "ERROR: Thư mục không tồn tại");
            }

            File[] logFiles = dir.listFiles((parent, name) -> name.toLowerCase().endsWith(".log"));
            if (logFiles == null || logFiles.length == 0) {
                log.warn("Không tìm thấy tệp log (.log) nào trong thư mục: {}", dirPath);
                return new ArchiveResponse(null, 0, 0, "SUCCESS: Không có tệp log nào cần nén");
            }

            // Target zip file in C:/data/logistics/archives/
            File archivesFolder = new File("C:/data/logistics/archives/");
            if (!archivesFolder.exists()) {
                boolean created = archivesFolder.mkdirs();
                if (created) {
                    log.info("Đã tạo thư mục lưu trữ: C:/data/logistics/archives/");
                }
            }

            if (!zipName.toLowerCase().endsWith(".zip")) {
                zipName += ".zip";
            }
            File zipFile = new File(archivesFolder, zipName);
            String archiveFilePath = zipFile.getAbsolutePath();

            long totalFreedSpaceBytes = 0;
            int filesArchivedCount = 0;

            log.info("Tiến hành nén {} file log vào {}", logFiles.length, archiveFilePath);
            byte[] buffer = new byte[4096];

            try (FileOutputStream fos = new FileOutputStream(zipFile);
                 ZipOutputStream zos = new ZipOutputStream(fos)) {

                for (File logFile : logFiles) {
                    if (!logFile.isFile()) continue;

                    try (FileInputStream fis = new FileInputStream(logFile)) {
                        ZipEntry zipEntry = new ZipEntry(logFile.getName());
                        zos.putNextEntry(zipEntry);

                        int length;
                        while ((length = fis.read(buffer)) >= 0) {
                            zos.write(buffer, 0, length);
                        }
                        zos.closeEntry();
                        totalFreedSpaceBytes += logFile.length();
                        filesArchivedCount++;
                    } catch (IOException e) {
                        log.error("Lỗi khi nén file log: {}", logFile.getName(), e);
                        throw e;
                    }
                }
            } catch (IOException e) {
                log.error("Lỗi I/O trong quá trình tạo file zip", e);
                return new ArchiveResponse(null, 0, 0, "ERROR: Quá trình nén file thất bại: " + e.getMessage());
            }

            // Xoá các file log gốc đã nén thành công
            for (File logFile : logFiles) {
                if (logFile.isFile()) {
                    boolean deleted = logFile.delete();
                    if (deleted) {
                        log.info("Đã xóa file log gốc: {}", logFile.getName());
                    } else {
                        log.warn("Không thể xóa file log gốc: {}", logFile.getName());
                    }
                }
            }

            log.info("Nén thành công {} file logs. Giải phóng {} bytes. Đường dẫn zip: {}", filesArchivedCount, totalFreedSpaceBytes, archiveFilePath);
            return new ArchiveResponse(archiveFilePath, filesArchivedCount, totalFreedSpaceBytes, "SUCCESS");
        };
    }

    /**
     * Chuyển đổi các MCP Tools của một client thành Spring AI ToolCallbacks và gắn tiền tố namespace để tránh trùng tên
     */
    private List<ToolCallback> toFunctionCallbacks(McpSyncClient client, String prefix) {
        var toolsList = client.listTools().tools();
        log.info("Tìm thấy {} tools cho namespace: {}", toolsList.size(), prefix);
        return toolsList.stream()
                .map(tool -> {
                    String prefixedName = prefix + tool.name();
                    log.info("Map MCP Tool [{}] -> [{}]", tool.name(), prefixedName);
                    return (ToolCallback) SyncMcpToolCallback.builder()
                            .mcpClient(client)
                            .tool(tool)
                            .prefixedToolName(prefixedName)
                            .build();
                })
                .toList();
    }

    @Bean
    @Primary
    public ChatClient chatClient(
            ChatClient.Builder builder,
            ChatMemory chatMemory,
            @Qualifier("postgresMcpClient") McpSyncClient postgresMcpClient,
            @Qualifier("filesystemMcpClient") McpSyncClient filesystemMcpClient,
            Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool
    ) {
        log.info("Khởi tạo ChatClient tích hợp Multi-Server MCP và Custom Tool...");

        List<ToolCallback> allToolCallbacks = new ArrayList<>();

        // Nạp các tool của postgresMcpClient (tiền tố postgres_)
        try {
            List<ToolCallback> postgresTools = toFunctionCallbacks(postgresMcpClient, "postgres_");
            allToolCallbacks.addAll(postgresTools);
            log.info("Nạp thành công {} tools từ Postgres MCP Server.", postgresTools.size());
        } catch (Exception e) {
            log.error("Không thể kết nối hoặc nạp tools từ Postgres MCP Server", e);
        }

        // Nạp các tool của filesystemMcpClient (tiền tố fs_)
        try {
            List<ToolCallback> filesystemTools = toFunctionCallbacks(filesystemMcpClient, "fs_");
            allToolCallbacks.addAll(filesystemTools);
            log.info("Nạp thành công {} tools từ Filesystem MCP Server.", filesystemTools.size());
        } catch (Exception e) {
            log.error("Không thể kết nối hoặc nạp tools từ Filesystem MCP Server", e);
        }

        // Nạp custom Java tool (archiveOldLogsTool) dưới dạng ToolCallback
        try {
            ToolCallback archiveToolCallback = FunctionToolCallback.builder("archiveOldLogsTool", archiveOldLogsTool)
                    .description("Nén các file log cũ thành tệp .zip và dọn dẹp giải phóng ổ cứng")
                    .inputType(ArchiveRequest.class)
                    .build();
            allToolCallbacks.add(archiveToolCallback);
            log.info("Nạp thành công custom Java tool: archiveOldLogsTool.");
        } catch (Exception e) {
            log.error("Không thể nạp custom Java tool: archiveOldLogsTool", e);
        }

        // In danh sách các tool được nạp ra console
        log.info("========== DANH SÁCH TOOLS ĐÃ ĐĂNG KÝ VÀO CHATCLIENT ==========");
        for (ToolCallback tc : allToolCallbacks) {
            log.info(" - Tool Name: [{}], Mô tả: {}", tc.getToolDefinition().name(), tc.getToolDefinition().description());
        }
        log.info("================================================================");

        return builder
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .defaultToolCallbacks(allToolCallbacks) // Đăng ký tất cả tool callbacks (gồm cả MCP và Custom Tool)
                .build();
    }
}
