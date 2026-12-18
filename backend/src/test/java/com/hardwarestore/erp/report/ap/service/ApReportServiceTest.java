package com.hardwarestore.erp.report.ap.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApReportServiceTest {

    @Test
    void assignsDueTodayToCurrentBucket() {
        assertEquals(0, ApReportService.agingBucket(0));
    }

    @Test
    void assignsOverdueBoundariesToCorrectBuckets() {
        assertEquals(1, ApReportService.agingBucket(1));
        assertEquals(1, ApReportService.agingBucket(30));
        assertEquals(2, ApReportService.agingBucket(31));
        assertEquals(2, ApReportService.agingBucket(60));
        assertEquals(3, ApReportService.agingBucket(61));
        assertEquals(3, ApReportService.agingBucket(90));
        assertEquals(4, ApReportService.agingBucket(91));
    }

    @Test
    void treatsNegativeOverdueDaysAsCurrent() {
        assertEquals(0, ApReportService.agingBucket(-1));
    }
}
