package com.grapple.esl.integration;

import com.grapple.esl.store.Store;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name="grapple.integration.mode", havingValue="mock", matchIfMissing=true)
public class MockCsvGateway implements CsvGateway {
    @Override public IntegrationResult submit(Store store, byte[] csv, String outcome) {
        boolean rejected="rejected".equals(outcome);
        return new IntegrationResult(rejected?"Rejected":"Accepted", rejected?422:202,
            rejected?"{\"error\":\"Simulated validation failure\"}":"{\"status\":\"accepted\"}",
            rejected?"Simulated Vusion API response: 422 Unprocessable Entity":"Simulated Vusion API response: 202 Accepted", "mock");
    }
}
