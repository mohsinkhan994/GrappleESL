package com.grapple.esl.audit;

import com.grapple.esl.integration.VusionImportStatusService.ImportStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VusionStatusMonitorTest {
    private ImportStatus result(
            String event,
            String records,
            int valid,
            int invalid,
            Integer ignored,
            Integer deleted) {
        return new ImportStatus(
                "id", event, records, 2, valid, invalid, ignored, 0, 0, deleted, null, null, null,
                List.of());
    }

    @Test
    void onlyFullyVerifiedRowsCanChangeCatalogue() {
        assertEquals(
                "applied",
                VusionStatusMonitor.catalogueState(result("SUCCESS", "FINISHED", 2, 0, 0, 0), 2));
        assertEquals(
                "unchanged",
                VusionStatusMonitor.catalogueState(result("SUCCESS", "FAILURE", 0, 2, 0, 0), 2));
        assertEquals(
                "review",
                VusionStatusMonitor.catalogueState(result("SUCCESS", "FINISHED", 1, 1, 0, 0), 2));
        assertEquals(
                "review",
                VusionStatusMonitor.catalogueState(result("SUCCESS", "FINISHED", 2, 0, 1, 0), 2));
        assertEquals(
                "review",
                VusionStatusMonitor.catalogueState(result("SUCCESS", "FINISHED", 2, 0, 0, 1), 2));
        assertEquals(
                "review",
                VusionStatusMonitor.catalogueState(result("SUCCESS", "FINISHED", 2, 0, 0, 0), 3));
        assertEquals(
                "review",
                VusionStatusMonitor.catalogueState(result("FAILURE", "FINISHED", 2, 0, 0, 0), 2));
    }
}
