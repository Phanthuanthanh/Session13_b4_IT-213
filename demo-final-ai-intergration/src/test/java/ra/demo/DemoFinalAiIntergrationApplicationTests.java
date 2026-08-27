package ra.demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import java.util.Map;

@SpringBootTest
class DemoFinalAiIntergrationApplicationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoads() {
        System.out.println("==========================================");
        System.out.println("DATABASE SCHEMA AND METADATA INQUIRY");
        System.out.println("==========================================");
        try {
            List<Map<String, Object>> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema='public'"
            );
            System.out.println("Tables in 'public' schema:");
            for (Map<String, Object> table : tables) {
                String tableName = (String) table.get("table_name");
                System.out.println(" - " + tableName);
                
                List<Map<String, Object>> columns = jdbcTemplate.queryForList(
                    "SELECT column_name, data_type FROM information_schema.columns WHERE table_name = ?",
                    tableName
                );
                for (Map<String, Object> col : columns) {
                    System.out.println("    * " + col.get("column_name") + " (" + col.get("data_type") + ")");
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println("==========================================");
    }
}

