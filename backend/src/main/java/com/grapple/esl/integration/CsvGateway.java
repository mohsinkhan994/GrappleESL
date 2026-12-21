package com.grapple.esl.integration;

import com.grapple.esl.store.Store;

public interface CsvGateway {
    IntegrationResult submit(Store store, byte[] csv, String mockOutcome);
}
