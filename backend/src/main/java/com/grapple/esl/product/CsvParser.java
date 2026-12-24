package com.grapple.esl.product;

import com.grapple.esl.common.ApiException;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Component;

@Component
public class CsvParser {
    public static final String CODE = "Iten Code";
    public static final List<String> TEMPLATE =
            List.of(
                    CODE,
                    "Dish Name",
                    "Allergens",
                    "Price",
                    "Dairy",
                    "Gluten",
                    "Fish",
                    "Egg",
                    "Gluten Free",
                    "Halal",
                    "Spice Level");

    public record Row(String code, Map<String, String> fields) {}

    public record Preview(List<String> headers, List<List<String>> rows, int count) {}

    public Preview preview(byte[] bytes) {
        List<Row> rows = parse(bytes);
        List<String> headers = List.copyOf(rows.getFirst().fields().keySet());
        return new Preview(
                headers,
                rows.stream()
                        .limit(10)
                        .map(row -> headers.stream().map(row.fields()::get).toList())
                        .toList(),
                rows.size());
    }

    public List<Row> parse(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > 2_000_000)
            throw ApiException.badRequest("CSV is empty or exceeds 2 MB.");
        String text;
        try {
            text =
                    StandardCharsets.UTF_8
                            .newDecoder()
                            .decode(ByteBuffer.wrap(bytes))
                            .toString()
                            .replaceFirst("^\uFEFF+", "");
        } catch (CharacterCodingException ex) {
            throw ApiException.badRequest("CSV must use UTF-8 encoding.");
        }
        try (var parser =
                CSVFormat.DEFAULT
                        .builder()
                        .setIgnoreEmptyLines(true)
                        .get()
                        .parse(new StringReader(text))) {
            Iterator<CSVRecord> iterator = parser.iterator();
            if (!iterator.hasNext()) throw ApiException.badRequest("The CSV is empty.");
            CSVRecord first = iterator.next();
            List<String> headers = new ArrayList<>();
            Set<String> normalized = new HashSet<>();
            for (String raw : first) {
                String name = canonical(raw.trim());
                if (name.isBlank() || !normalized.add(name.toLowerCase(Locale.ROOT)))
                    throw ApiException.badRequest("CSV headers must be nonempty and unique.");
                headers.add(name);
            }
            if (!headers.contains(CODE))
                throw ApiException.badRequest("Include an Iten Code or Item Code column.");
            Set<String> codes = new HashSet<>();
            List<Row> rows = new ArrayList<>();
            while (iterator.hasNext()) {
                CSVRecord next = iterator.next();
                if (next.stream().allMatch(String::isEmpty)) continue;
                if (next.size() != headers.size())
                    throw ApiException.badRequest(
                            "Row " + next.getRecordNumber() + " has the wrong number of fields.");
                Map<String, String> fields = new LinkedHashMap<>();
                for (int index = 0; index < headers.size(); index++)
                    fields.put(headers.get(index), next.get(index));
                String code = fields.get(CODE).trim();
                if (code.isBlank() || code.length() > 250 || !codes.add(code))
                    throw ApiException.badRequest(
                            "Missing, oversized or duplicate item code on row "
                                    + next.getRecordNumber()
                                    + ".");
                fields.put(CODE, code);
                String price = fields.getOrDefault("Price", "").trim();
                if (!price.isEmpty() && !price.matches("[0-9]+(\\.[0-9]+)?"))
                    throw ApiException.badRequest(
                            "Invalid price on row " + next.getRecordNumber() + ".");
                rows.add(new Row(code, fields));
                if (rows.size() > 10000)
                    throw ApiException.badRequest("CSV exceeds 10000 products.");
            }
            if (rows.isEmpty()) throw ApiException.badRequest("Add at least one product row.");
            return rows;
        } catch (IOException | java.io.UncheckedIOException ex) {
            throw ApiException.badRequest(
                    "Malformed CSV: check quotation marks and field separators.");
        }
    }

    public byte[] encodeProduct(Map<String, String> fields) {
        try {
            StringWriter writer = new StringWriter();
            try (CSVPrinter csv = new CSVPrinter(writer, CSVFormat.DEFAULT)) {
                csv.printRecord(TEMPLATE);
                csv.printRecord(
                        TEMPLATE.stream().map(name -> fields.getOrDefault(name, "")).toList());
            }
            return writer.toString().getBytes(StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create product CSV", ex);
        }
    }

    static String canonical(String header) {
        if (header.equalsIgnoreCase("Item Code")) return CODE;
        return TEMPLATE.stream()
                .filter(value -> value.equalsIgnoreCase(header))
                .findFirst()
                .orElse(header);
    }
}
