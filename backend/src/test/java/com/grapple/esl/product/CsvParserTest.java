package com.grapple.esl.product;

import com.grapple.esl.common.ApiException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CsvParserTest {
    private final CsvParser parser = new CsvParser();

    private byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void dynamicallyReadsReorderedHeadersAndQuotedValues() {
        var row =
                parser.parse(
                                bytes(
                                        "\uFEFF\uFEFFCalories,Item Code,Description\r\n340,001,\"Pepper, cheese\"\r\n"))
                        .getFirst();
        assertEquals("001", row.code());
        assertEquals("340", row.fields().get("Calories"));
        assertEquals("Pepper, cheese", row.fields().get("Description"));
    }

    @Test
    void previewUsesTheSameValidationAndReturnsOnlyTenRows() {
        String csv = "Item Code,Calories,Name\n";
        for (int i = 1; i <= 12; i++) csv += i + ",340,Food\n";
        var preview = parser.preview(bytes(csv));
        assertEquals(java.util.List.of("Iten Code", "Calories", "Name"), preview.headers());
        assertEquals(12, preview.count());
        assertEquals(10, preview.rows().size());
        assertEquals(java.util.List.of("1", "340", "Food"), preview.rows().getFirst());
        String invalid = csv + "x".repeat(251) + ",340,Food\n";
        assertEquals(
                assertThrows(ApiException.class, () -> parser.parse(bytes(invalid))).getMessage(),
                assertThrows(ApiException.class, () -> parser.preview(bytes(invalid)))
                        .getMessage());
    }

    @Test
    void detectsDuplicateOrMissingItemCode() {
        assertThrows(ApiException.class, () -> parser.parse(bytes("Item Code,Iten Code\n1,2")));
        assertThrows(ApiException.class, () -> parser.parse(bytes("Price,Name\n2,Food")));
        assertThrows(ApiException.class, () -> parser.parse(bytes("Item Code,Price\n1,invalid")));
    }
}
