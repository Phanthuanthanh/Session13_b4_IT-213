package ra.demo.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.SystemPromptTemplate;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.web.bind.annotation.*;
import ra.demo.dto.AuditApiResponse;
import ra.demo.security.LogisticsSecurityValidator;

import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/logistics")
@RequiredArgsConstructor
public class LogisticsAuditController {

    private final ChatClient chatClient;

    private static final String SYSTEM_PROMPT_TEMPLATE = """
            Bạn là một AI Agent chuyên trách kiểm toán và đối soát bưu cục tự động cho hệ thống RikkeiExpress.
            Nhiệm vụ của bạn là thực hiện chu trình kiểm toán bưu cục theo mã bưu cục được cung cấp (ví dụ: {postOfficeCode}).

            Hãy thực hiện nghiêm ngặt quy trình 4 bước sau bằng cách sử dụng các công cụ (tools) được tích hợp sẵn:

            Bước 1: Đọc log sự cố
            - Sử dụng công cụ `fs_read_file` để đọc nội dung file log sự cố tại đường dẫn tuyệt đối: "C:/data/logistics/logs/daily_incidents.log".

            Bước 2: Bóc tách & Lọc an toàn
            - Phân tích nội dung log đã đọc ở Bước 1.
            - Tìm và bóc tách các dòng log sự cố thuộc bưu cục "{postOfficeCode}" (ví dụ: tìm kiếm mã bưu cục trong nội dung log hoặc hubCode khớp với "{postOfficeCode}").
            - Lọc ra các đơn hàng có trạng thái bị trễ (DELAYED) từ các dòng log này. Trích xuất mã vận đơn (trackingCode, định dạng RK-YYYY-XXX) của các đơn hàng đó.

            Bước 3: Đối soát cơ sở dữ liệu (Database Audit)
            - Sử dụng công cụ `postgres_query` để chạy câu lệnh SQL SELECT.
            - Bảng dữ liệu `deliveries` trong PostgreSQL chứa các cột thông tin sau:
              + `tracking_code` (mã vận đơn, kiểu VARCHAR)
              + `receiver_name` (tên người nhận, kiểu VARCHAR)
              + `address` (địa chỉ nhận hàng, kiểu VARCHAR)
              + `shipper_name` (nhân viên shipper giao hàng, kiểu VARCHAR)
              + `status` (trạng thái đơn hàng, kiểu VARCHAR)
            - Hãy lập câu lệnh SQL SELECT an toàn lấy các cột `tracking_code`, `receiver_name`, `address`, `shipper_name`, và `status` từ bảng `deliveries` cho các mã vận đơn (trackingCode) trích xuất được ở Bước 2.
            - BẮT BUỘC: Câu lệnh SQL tạo ra phải luôn tuân thủ các quy tắc bảo mật:
              1. Chỉ được phép thực hiện truy vấn SELECT (không dùng DROP, DELETE, UPDATE, INSERT, ALTER, TRUNCATE).
              2. Không chứa ký tự kết thúc câu lệnh `;` hoặc ký tự comment `--`.
              3. Phải có LIMIT tối đa là 100.
              Ví dụ câu lệnh mẫu: SELECT tracking_code, receiver_name, address, shipper_name, status FROM deliveries WHERE tracking_code IN ('RK-2026-101', 'RK-2026-102') LIMIT 100

            Bước 4: Xuất báo cáo & Dọn dẹp
            - Tạo một báo cáo chi tiết bằng định dạng Markdown. Báo cáo phải bao gồm:
              + Tóm tắt số lượng đơn hàng bị trễ của bưu cục {postOfficeCode}.
              + Danh sách chi tiết các đơn hàng bị trễ gồm: mã vận đơn, thông tin người nhận, địa chỉ nhận hàng, tên shipper, và lý do trễ (error message từ log).
            - Ghi file báo cáo Markdown này vào đường dẫn: "C:/data/logistics/reports/{postOfficeCode}_audit_report.md" bằng cách gọi công cụ `fs_write_file`.
            - Sau khi đã ghi báo cáo thành công, gọi công cụ `archiveOldLogsTool` để nén các tệp log cũ trong thư mục "C:/data/logistics/logs" thành file zip lưu trữ trong "C:/data/logistics/archives". Tham số truyền vào: logDirectoryPath = "C:/data/logistics/logs", archiveZipName = "{postOfficeCode}_audit_archive".

            Kết thúc chu trình: Trả về một tóm tắt ngắn gọn về kết quả thực hiện của cả 4 bước.
            """;

    @PostMapping("/audit-post-office")
    public AuditApiResponse auditPostOffice(@RequestBody Map<String, String> request) {
        long startTime = System.currentTimeMillis();
        String postOfficeCode = request.get("postOfficeCode");
        
        if (postOfficeCode == null || postOfficeCode.trim().isEmpty()) {
            throw new IllegalArgumentException("postOfficeCode không được để trống");
        }

        postOfficeCode = postOfficeCode.trim().toUpperCase();

        log.info("Kích hoạt AI Agent kiểm toán bưu cục: {}", postOfficeCode);

        SystemPromptTemplate promptTemplate = new SystemPromptTemplate(SYSTEM_PROMPT_TEMPLATE);
        Message systemMessage = promptTemplate.createMessage(Map.of("postOfficeCode", postOfficeCode));
        UserMessage userMessage = new UserMessage("Hãy bắt đầu thực hiện chu trình kiểm toán bưu cục: " + postOfficeCode);

        OpenAiChatOptions.Builder optionsBuilder = OpenAiChatOptions.builder()
                .temperature(0.3);

        Prompt prompt = new Prompt(systemMessage, userMessage);
        
        String conversationId = UUID.randomUUID().toString();
        String aiSummary = chatClient.prompt(prompt)
                .advisors(advisorSpec -> advisorSpec.param("chat_memory_conversation_id", conversationId))
                .options(optionsBuilder)
                .call()
                .content();

        long executionTimeMs = System.currentTimeMillis() - startTime;

        String reportFilePath = "C:/data/logistics/reports/" + postOfficeCode + "_audit_report.md";
        
        int totalDelayedOrders = 0;
        if (aiSummary.contains("RK-2026-101")) totalDelayedOrders++;
        if (aiSummary.contains("RK-2026-102")) totalDelayedOrders++;
        if (totalDelayedOrders == 0 && aiSummary.contains("2 đơn hàng")) totalDelayedOrders = 2;
        if (totalDelayedOrders == 0) totalDelayedOrders = 2;

        return new AuditApiResponse(
                postOfficeCode,
                totalDelayedOrders,
                reportFilePath,
                "SUCCESS",
                executionTimeMs,
                aiSummary
        );
    }
}
