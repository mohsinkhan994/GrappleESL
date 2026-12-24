package com.grapple.esl.product;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProductRepositoryTest {
    @Test
    void keepsEstablishedFieldSpellingAndLatestValue() {
        Map<String, String> legacy = new LinkedHashMap<>();
        legacy.put("Iten Code", "001");
        legacy.put("Calories", "100");
        legacy.put("calories", "120");
        legacy.put("Description", "Food");
        var merged =
                ProductRepository.mergeFields(
                        legacy, Map.of("CALORIES", "150", "Item Code", "001"));
        assertEquals(Map.of("Iten Code", "001", "Calories", "150", "Description", "Food"), merged);
        assertEquals("120", ProductRepository.mergeFields(legacy, Map.of()).get("Calories"));
    }
}
