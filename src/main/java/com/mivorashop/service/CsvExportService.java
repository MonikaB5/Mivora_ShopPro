package com.mivorashop.service;

import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Generates RFC-4180 CSV with spreadsheet formula-injection neutralization.
 */
@Service
public class CsvExportService {

    public String toCsv(List<String> headers, List<List<Object>> rows) {
        StringBuilder sb = new StringBuilder();
        appendRow(sb, headers.stream().map(Object.class::cast).toList());
        for (List<Object> row : rows) {
            appendRow(sb, row);
        }
        return sb.toString();
    }

    private void appendRow(StringBuilder sb, List<Object> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(',');
            String s = values.get(i) == null ? "" : String.valueOf(values.get(i));
            // Neutralize spreadsheet formula injection
            if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
                s = "'" + s;
            }
            if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
                sb.append('"').append(s.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(s);
            }
        }
        sb.append("\r\n");
    }
}
