package ra.demo.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class DatabaseInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) throws Exception {
        log.info("========== ĐANG KIỂM TRA VÀ KHỞI TẠO CƠ SỞ DỮ LIỆU LOGISTICS ==========");
        try {
            // Lấy danh sách các bảng trong schema public
            List<Map<String, Object>> tables = jdbcTemplate.queryForList(
                    "SELECT table_name FROM information_schema.tables WHERE table_schema='public'"
            );
            
            log.info("Danh sách các bảng hiện có:");
            for (Map<String, Object> t : tables) {
                String tableName = (String) t.get("table_name");
                log.info(" - Bảng: {}", tableName);
                
                // Lấy thông tin cột
                List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                        "SELECT column_name, data_type FROM information_schema.columns WHERE table_name = ?",
                        tableName
                );
                for (Map<String, Object> col : columns) {
                    log.info("    * Cột: {} ({})", col.get("column_name"), col.get("data_type"));
                }
            }

            // Tạo bảng post_offices nếu chưa có
            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS post_offices (
                    id VARCHAR(10) PRIMARY KEY,
                    name VARCHAR(100) NOT NULL,
                    city VARCHAR(50) NOT NULL,
                    region VARCHAR(20) NOT NULL
                )
            """);

            // Tạo bảng deliveries nếu chưa có (thêm đầy đủ cột thông tin người nhận, địa chỉ, shipper)
            jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS deliveries (
                    id VARCHAR(20) PRIMARY KEY,
                    tracking_code VARCHAR(20) UNIQUE NOT NULL,
                    post_office_id VARCHAR(10) REFERENCES post_offices(id),
                    status VARCHAR(20) NOT NULL,
                    created_at TIMESTAMP NOT NULL,
                    delivered_at TIMESTAMP,
                    shipping_fee DECIMAL(10,2) NOT NULL,
                    receiver_name VARCHAR(100),
                    address VARCHAR(200),
                    shipper_name VARCHAR(100)
                )
            """);

            // Thêm dữ liệu mẫu vào post_offices
            jdbcTemplate.execute("""
                INSERT INTO post_offices (id, name, city, region)
                VALUES ('HN-01', 'Bưu cục Hoàn Kiếm', 'Hà Nội', 'Miền Bắc')
                ON CONFLICT (id) DO NOTHING
            """);
            
            jdbcTemplate.execute("""
                INSERT INTO post_offices (id, name, city, region)
                VALUES ('SG-02', 'Bưu cục Quận 1', 'TP. Hồ Chí Minh', 'Miền Nam')
                ON CONFLICT (id) DO NOTHING
            """);

            // Thêm dữ liệu mẫu vào deliveries cho các đơn hàng bị trễ của HN-01
            jdbcTemplate.execute("""
                INSERT INTO deliveries (id, tracking_code, post_office_id, status, created_at, shipping_fee, receiver_name, address, shipper_name)
                VALUES ('DEL-101', 'RK-2026-101', 'HN-01', 'DELAYED', NOW(), 35000.00, 'Nguyen Van An', '12 Phố Lý Thường Kiệt, Hoàn Kiếm, Hà Nội', 'Shipper Nguyen Van Binh')
                ON CONFLICT (tracking_code) DO NOTHING
            """);

            jdbcTemplate.execute("""
                INSERT INTO deliveries (id, tracking_code, post_office_id, status, created_at, shipping_fee, receiver_name, address, shipper_name)
                VALUES ('DEL-102', 'RK-2026-102', 'HN-01', 'DELAYED', NOW(), 42000.00, 'Tran Thi Binh', '88 Phố Hàng Đào, Hoàn Kiếm, Hà Nội', 'Shipper Le Van Nam')
                ON CONFLICT (tracking_code) DO NOTHING
            """);

            jdbcTemplate.execute("""
                INSERT INTO deliveries (id, tracking_code, post_office_id, status, created_at, shipping_fee, receiver_name, address, shipper_name)
                VALUES ('DEL-103', 'RK-2026-103', 'SG-02', 'DELAYED', NOW(), 28000.00, 'Le Van Cuong', '45 Lê Lợi, Quận 1, TP HCM', 'Shipper Tran Minh Hoang')
                ON CONFLICT (tracking_code) DO NOTHING
            """);

            log.info("========== ĐÃ HOÀN TẤT KHỞI TẠO CƠ SỞ DỮ LIỆU MẪU LOGISTICS ==========");

        } catch (Exception e) {
            log.error("Lỗi khi kiểm tra hoặc khởi tạo cơ sở dữ liệu mẫu: ", e);
        }
    }
}
