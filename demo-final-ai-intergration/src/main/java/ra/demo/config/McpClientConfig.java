package ra.demo.config;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.json.McpJsonDefaults;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Configuration
public class McpClientConfig {

    @Value("${spring.datasource.url}")
    private String dbUrl;

    @Value("${spring.datasource.username}")
    private String dbUsername;

    @Value("${spring.datasource.password}")
    private String dbPassword;

    @Value("${mcp.filesystem.path:C:/data/logistics/}")
    private String rawLogisticsPath;

    @Bean(destroyMethod = "close")
    public McpSyncClient postgresMcpClient() {
        String connectionString = getPostgresConnectionString();
        
        ServerParameters params = ServerParameters.builder("cmd.exe")
                .args("/c", "npx", "-y", "@modelcontextprotocol/server-postgres", connectionString)
                .build();

        StdioClientTransport transport = new StdioClientTransport(params, McpJsonDefaults.getMapper());

        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(45))
                .build();

        client.initialize();
        return client;
    }

    @Bean(destroyMethod = "close")
    public McpSyncClient filesystemMcpClient() {
        String normalizedPath = getNormalizedPath(rawLogisticsPath);
        
        File folder = new File(normalizedPath);
        if (!folder.exists()) {
            folder.mkdirs();
        }

        ServerParameters params = ServerParameters.builder("cmd.exe")
                .args("/c", "npx", "-y", "@modelcontextprotocol/server-filesystem", normalizedPath)
                .build();

        StdioClientTransport transport = new StdioClientTransport(params, McpJsonDefaults.getMapper());

        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(45))
                .build();

        client.initialize();
        return client;
    }

    private String getPostgresConnectionString() {
        try {
            String hostPortDb = dbUrl.substring(dbUrl.indexOf("//") + 2);
            if (hostPortDb.contains("?")) {
                hostPortDb = hostPortDb.substring(0, hostPortDb.indexOf("?"));
            }
            String hostPort = hostPortDb;
            if (hostPortDb.contains("/")) {
                hostPort = hostPortDb.substring(0, hostPortDb.lastIndexOf("/"));
            }
            
            String encodedPassword = URLEncoder.encode(dbPassword, StandardCharsets.UTF_8.name());
            return String.format("postgresql://%s:%s@%s/postgres", dbUsername, encodedPassword, hostPort);
        } catch (Exception e) {
            return "postgresql://postgres.lsdqxwrqfgqikaikjcvs:Rikkeiedu123%40@aws-0-ap-northeast-2.pooler.supabase.com:6543/postgres";
        }
    }

    private String getNormalizedPath(String rawPath) {
        if (rawPath == null) {
            return "";
        }
        String normalized = rawPath.replace("\\", "/");
        if (!normalized.endsWith("/")) {
            normalized = normalized + "/";
        }
        return normalized;
    }
}
