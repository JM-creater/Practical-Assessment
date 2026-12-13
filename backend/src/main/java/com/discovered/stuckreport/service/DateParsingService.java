package com.discovered.stuckreport.service;

import org.apache.poi.ss.usermodel.DateUtil;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;

@Service
public class DateParsingService {

    // Excel serial dates roughly spanning 1954-10-03 (20000) to 2119-01-08 (80000)
    private static final double MIN_EXCEL_SERIAL = 20000.0;
    private static final double MAX_EXCEL_SERIAL = 80000.0;

    private static final List<DateTimeFormatter> FORMATTERS = List.of(
            // 1. ISO yyyy-MM-dd (e.g. 2026-11-10)
            DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.ENGLISH)
                    .withResolverStyle(ResolverStyle.STRICT),
            // 2. d MMM yyyy case-insensitive (e.g. 12 Nov 2026, 2 Nov 2026)
            new DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern("d MMM uuuu")
                    .toFormatter(Locale.ENGLISH)
                    .withResolverStyle(ResolverStyle.STRICT),
            // 2b. d MMMM yyyy (e.g. 12 November 2026)
            new DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern("d MMMM uuuu")
                    .toFormatter(Locale.ENGLISH)
                    .withResolverStyle(ResolverStyle.STRICT),
            // 2c. d-MMM-yyyy (e.g. 12-Nov-2026)
            new DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern("d-MMM-uuuu")
                    .toFormatter(Locale.ENGLISH)
                    .withResolverStyle(ResolverStyle.STRICT),
            // 3. m/d/yyyy (e.g. 11/12/2026, 1/5/2026)
            DateTimeFormatter.ofPattern("M/d/uuuu", Locale.ENGLISH)
                    .withResolverStyle(ResolverStyle.STRICT),
            // 4. yyyy/MM/dd fallback
            DateTimeFormatter.ofPattern("uuuu/MM/dd", Locale.ENGLISH)
                    .withResolverStyle(ResolverStyle.STRICT)
    );

    public DateParseResult parse(String rawText, Double excelSerial) {
        if (excelSerial != null) {
            if (excelSerial >= MIN_EXCEL_SERIAL && excelSerial <= MAX_EXCEL_SERIAL) {
                try {
                    LocalDate date = DateUtil.getLocalDateTime(excelSerial).toLocalDate();
                    return DateParseResult.parsed(date);
                } catch (Exception ignored) {
                    return DateParseResult.unparseable(rawText != null ? rawText : String.valueOf(excelSerial));
                }
            }
            return DateParseResult.unparseable(rawText != null ? rawText : String.valueOf(excelSerial));
        }

        if (rawText == null || rawText.trim().isEmpty()) {
            return DateParseResult.blank();
        }

        String cleaned = rawText.trim().replaceAll("\\s+", " ");

        // Handle ISO timestamp prefixes such as "2026-11-10T14:30:00" or "2026-11-10 14:30:00"
        String candidate = cleaned;
        if (cleaned.matches("^\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}.*")) {
            candidate = cleaned.substring(0, 10);
        }

        for (DateTimeFormatter formatter : FORMATTERS) {
            try {
                LocalDate parsed = LocalDate.parse(candidate, formatter);
                return DateParseResult.parsed(parsed);
            } catch (DateTimeParseException ignored) {
                // try next formatter
            }
        }

        // Handle stringified Excel serial numbers in CSV exports (e.g., "46336" or "46336.0")
        if (cleaned.matches("^\\d{5}(\\.\\d+)?$")) {
            try {
                double serial = Double.parseDouble(cleaned);
                if (serial >= MIN_EXCEL_SERIAL && serial <= MAX_EXCEL_SERIAL) {
                    LocalDate date = DateUtil.getLocalDateTime(serial).toLocalDate();
                    return DateParseResult.parsed(date);
                }
            } catch (Exception ignored) {
                // fall through to unparseable
            }
        }

        return DateParseResult.unparseable(cleaned);
    }

    public enum Status {
        BLANK,
        PARSED,
        UNPARSEABLE
    }

    public record DateParseResult(Status status, LocalDate date, String rawValue) {
        public static DateParseResult blank() {
            return new DateParseResult(Status.BLANK, null, "");
        }

        public static DateParseResult parsed(LocalDate date) {
            return new DateParseResult(Status.PARSED, date, null);
        }

        public static DateParseResult unparseable(String rawValue) {
            return new DateParseResult(Status.UNPARSEABLE, null, rawValue);
        }
    }
}
