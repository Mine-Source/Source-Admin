package com.sourceadmin.database.repository;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuditRepositoryLimitTest {

    @Test
    void auditQueriesHaveAnExplicitBoundThatStillAllowsTheConfiguredCsvExport() {
        assertEquals(1, AuditRepository.safeLimit(-1));
        assertEquals(36, AuditRepository.safeLimit(36));
        assertEquals(5000, AuditRepository.safeLimit(5000));
        assertEquals(5000, AuditRepository.safeLimit(Integer.MAX_VALUE));
    }
}
