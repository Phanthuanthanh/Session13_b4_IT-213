package ra.demo.security;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LogisticsSecurityValidator {

    public static String validateSql(String rawSql) {
        if (rawSql == null || rawSql.trim().isEmpty()) {
            throw new SecurityException("Security Exception: SQL query cannot be null or empty.");
        }

        String sql = rawSql.trim();

        if (!sql.substring(0, Math.min(sql.length(), 6)).equalsIgnoreCase("SELECT")) {
            throw new SecurityException("Security Exception: Only SELECT queries are allowed.");
        }

        if (sql.contains(";") || sql.contains("--")) {
            throw new SecurityException("Security Exception: Dangerous characters (; or --) detected.");
        }

        String[] forbiddenKeywords = {"DROP", "DELETE", "UPDATE", "INSERT", "ALTER", "TRUNCATE"};
        for (String keyword : forbiddenKeywords) {
            Pattern pattern = Pattern.compile("\\b" + keyword + "\\b", Pattern.CASE_INSENSITIVE);
            if (pattern.matcher(sql).find()) {
                throw new SecurityException("Security Exception: Dangerous SQL keyword detected: " + keyword);
            }
        }

        Pattern limitPattern = Pattern.compile("\\bLIMIT\\s+(\\d+)\\b", Pattern.CASE_INSENSITIVE);
        Matcher matcher = limitPattern.matcher(sql);
        if (matcher.find()) {
            int limitValue = Integer.parseInt(matcher.group(1));
            if (limitValue > 100) {
                sql = matcher.replaceFirst("LIMIT 100");
            }
        } else {
            Pattern limitWordPattern = Pattern.compile("\\bLIMIT\\b", Pattern.CASE_INSENSITIVE);
            if (!limitWordPattern.matcher(sql).find()) {
                sql = sql + " LIMIT 100";
            }
        }

        return sql;
    }

    public static Path sanitizeReportPath(String baseDir, String userFileName) {
        if (baseDir == null || userFileName == null) {
            throw new IllegalArgumentException("Base directory and file name cannot be null.");
        }
        Path base = Paths.get(baseDir).toAbsolutePath().normalize();
        Path target = base.resolve(userFileName).toAbsolutePath().normalize();
        
        if (!target.startsWith(base)) {
            throw new SecurityException("Security Exception: Path Traversal attack detected! Access denied.");
        }
        return target;
    }
}
