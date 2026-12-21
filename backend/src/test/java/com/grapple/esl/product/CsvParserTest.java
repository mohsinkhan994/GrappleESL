package com.grapple.esl.product;

import com.grapple.esl.common.ApiException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CsvParserTest {
    private final CsvParser parser=new CsvParser();
    private byte[] bytes(String value){return value.getBytes(StandardCharsets.UTF_8);}
    @Test void dynamicallyReadsReorderedHeadersAndQuotedValues(){
        var row=parser.parse(bytes("\uFEFF\uFEFFCalories,Item Code,Description\r\n340,001,\"Pepper, cheese\"\r\n")).getFirst();
        assertEquals("001",row.code());assertEquals("340",row.fields().get("Calories"));assertEquals("Pepper, cheese",row.fields().get("Description"));
    }
    @Test void detectsDuplicateOrMissingItemCode(){
        assertThrows(ApiException.class,()->parser.parse(bytes("Item Code,Iten Code\n1,2")));
        assertThrows(ApiException.class,()->parser.parse(bytes("Price,Name\n2,Food")));
        assertThrows(ApiException.class,()->parser.parse(bytes("Item Code,Price\n1,invalid")));
    }
}
