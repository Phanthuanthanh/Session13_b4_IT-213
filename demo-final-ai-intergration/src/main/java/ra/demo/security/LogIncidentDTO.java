package ra.demo.security;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record LogIncidentDTO(
    String timestamp,
    String serviceName,
    String hubCode,
    String trackingCode,
    String maskedCustomer,
    String errorMessage
) {
    public LogIncidentDTO {
        if (trackingCode == null || !trackingCode.matches("^RK-\\d{4}-\\d{3}$")) {
            throw new IllegalArgumentException("Invalid tracking code format (expected RK-\\d{4}-\\d{3}): " + trackingCode);
        }
        maskedCustomer = maskCustomerInfo(maskedCustomer);
    }

    public static String maskCustomerInfo(String rawCustomer) {
        if (rawCustomer == null || rawCustomer.trim().isEmpty()) {
            return "";
        }

        if (rawCustomer.contains("***") && rawCustomer.contains("****")) {
            return rawCustomer;
        }

        Pattern pattern = Pattern.compile("^(.*?)\\s*\\((?:Phone:\\s*)?(\\d+)\\)$", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(rawCustomer.trim());
        
        if (matcher.matches()) {
            String namePart = matcher.group(1).trim();
            String phonePart = matcher.group(2).trim();

            String[] nameWords = namePart.split("\\s+");
            String maskedName = "";
            if (nameWords.length > 0) {
                String firstWord = nameWords[0];
                String lastWord = nameWords[nameWords.length - 1];

                String maskedFirst = firstWord.substring(0, 1) + "***";
                if (nameWords.length > 1) {
                    String maskedLast = lastWord.substring(0, 1) + "***";
                    maskedName = maskedFirst + " " + maskedLast;
                } else {
                    maskedName = maskedFirst;
                }
            }

            String maskedPhone = phonePart;
            if (phonePart.length() >= 7) {
                int len = phonePart.length();
                maskedPhone = phonePart.substring(0, 3) + "****" + phonePart.substring(len - 3);
            }

            return maskedName + " (" + maskedPhone + ")";
        }

        return rawCustomer;
    }

    public static LogIncidentDTO fromLogLine(String logLine) {
        if (logLine == null || logLine.trim().isEmpty()) {
            throw new IllegalArgumentException("Log line cannot be null or empty.");
        }

        Pattern logPattern = Pattern.compile(
            "^\\[(.*?)\\]\\s+ERROR\\s+\\[(.*?)\\]\\s+-\\s+(.*?)\\!\\s+Tracking:\\s*([^,\\s]+),\\s+Hub:\\s*([^,\\s]+),.*Customer:\\s*(.*)$",
            Pattern.CASE_INSENSITIVE
        );
        
        Matcher matcher = logPattern.matcher(logLine.trim());
        if (matcher.find()) {
            String timestamp = matcher.group(1).trim();
            String serviceName = matcher.group(2).trim();
            String errorDesc = matcher.group(3).trim();
            String trackingCode = matcher.group(4).trim();
            String hubCode = matcher.group(5).trim();
            String customerInfo = matcher.group(6).trim();

            String errorMessage = errorDesc + "!";
            
            return new LogIncidentDTO(
                timestamp,
                serviceName,
                hubCode,
                trackingCode,
                customerInfo,
                errorMessage
            );
        }
        
        throw new IllegalArgumentException("Log line does not match expected format.");
    }
}
