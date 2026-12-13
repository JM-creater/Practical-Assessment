package com.discovered.stuckreport.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DateParsingServiceTest {

    private DateParsingService service;

    @BeforeEach
    void setUp() {
        service = new DateParsingService();
    }

    @ParameterizedTest
    @CsvSource({
            "2026-11-10, 2026-11-10",
            "12 Nov 2026, 2026-11-12",
            "2 Nov 2026, 2026-11-02",
            "12 NOV 2026, 2026-11-12",
            "12 November 2026, 2026-11-12",
            "12-Nov-2026, 2026-11-12",
            "11/12/2026, 2026-11-12",
            "1/5/2026, 2026-01-05",
            "2026-11-10T14:30:00, 2026-11-10",
            "2026-11-10 09:15:00, 2026-11-10",
            "46336, 2026-11-10",
            "46336.0, 2026-11-10"
    })
    void parsesSupportedStringDateFormats(String raw, String expectedIso) {
        DateParsingService.DateParseResult result = service.parse(raw, null);
        assertThat(result.status()).isEqualTo(DateParsingService.Status.PARSED);
        assertThat(result.date()).isEqualTo(LocalDate.parse(expectedIso));
    }

    @Test
    void parsesExcelSerialDates() {
        // 46336.0 -> 2026-11-10, 46356.0 -> 2026-11-30
        DateParsingService.DateParseResult r1 = service.parse("2026-11-10", 46336.0);
        DateParsingService.DateParseResult r2 = service.parse("30 Nov 2026", 46356.0);

        assertThat(r1.status()).isEqualTo(DateParsingService.Status.PARSED);
        assertThat(r1.date()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(r2.status()).isEqualTo(DateParsingService.Status.PARSED);
        assertThat(r2.date()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void handlesBlankAndNullDates() {
        assertThat(service.parse(null, null).status()).isEqualTo(DateParsingService.Status.BLANK);
        assertThat(service.parse("", null).status()).isEqualTo(DateParsingService.Status.BLANK);
        assertThat(service.parse("   ", null).status()).isEqualTo(DateParsingService.Status.BLANK);
    }

    @ParameterizedTest
    @ValueSource(strings = {"TBD", "not-a-date", "2026-02-30", "2026-13-01", "13/40/2026", "999999"})
    void reportsUnparseableDatesWithoutCrashing(String badDate) {
        DateParsingService.DateParseResult result = service.parse(badDate, null);
        assertThat(result.status()).isEqualTo(DateParsingService.Status.UNPARSEABLE);
        assertThat(result.date()).isNull();
        assertThat(result.rawValue()).isEqualTo(badDate);
    }
}
