package com.grapple.esl.product;

import java.time.Instant;
import java.sql.ResultSet;
import java.sql.SQLException;
import com.grapple.esl.common.PageResult;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Repository
public class ProductRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public ProductRepository(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    private Map<String, String> decode(String value) {
        return mergeFields(
                Map.of(),
                json.readValue(value, new TypeReference<LinkedHashMap<String, String>>() {}));
    }

    static Map<String, String> mergeFields(
            Map<String, String> current, Map<String, String> submitted) {
        Map<String, String> fields = new LinkedHashMap<>();
        Map<String, String> names = new HashMap<>();
        for (Map<String, String> source : List.of(current, submitted)) {
            source.forEach(
                    (name, value) -> {
                        String canonical = CsvParser.canonical(name);
                        String established =
                                names.computeIfAbsent(
                                        canonical.toLowerCase(Locale.ROOT), key -> canonical);
                        fields.put(established, value);
                    });
        }
        return fields;
    }

    private static String placeholders(int size) {
        return String.join(",", Collections.nCopies(size, "?"));
    }

    private static String scope(List<String> storeIds) {
        return " FROM products p WHERE p.store_id IN (" + placeholders(storeIds.size()) + ")";
    }

    private Product map(ResultSet rs, int row) throws SQLException {
        return new Product(
                rs.getString("store_id"),
                rs.getString("code"),
                decode(rs.getString("fields")),
                rs.getString("updated"));
    }

    public List<Product> findForStores(List<String> storeIds) {
        if (storeIds.isEmpty()) return List.of();
        return jdbc.query(
                "SELECT p.*" + scope(storeIds) + " ORDER BY p.store_id,p.code",
                this::map,
                storeIds.toArray());
    }

    public long countForStores(List<String> storeIds) {
        if (storeIds.isEmpty()) return 0;
        return jdbc.queryForObject(
                "SELECT count(*)" + scope(storeIds), Long.class, storeIds.toArray());
    }

    public List<String> columnsForStores(List<String> storeIds) {
        if (storeIds.isEmpty()) return List.of();
        List<String> names =
                jdbc.queryForList(
                        """
            SELECT name FROM (
                SELECT DISTINCT ON (lower(f.name COLLATE grapple_natural)) f.name,p.store_id,p.code,f.ordinal
                FROM products p CROSS JOIN LATERAL json_each(p.fields::json) WITH ORDINALITY AS f(name,value,ordinal)
                WHERE p.store_id IN ("""
                                + placeholders(storeIds.size())
                                + """
                ) ORDER BY lower(f.name COLLATE grapple_natural),p.store_id,p.code,f.ordinal
            ) fields ORDER BY store_id,code,ordinal
            """,
                        String.class,
                        storeIds.toArray());
        Map<String, String> columns = new LinkedHashMap<>();
        for (String name : names) {
            String canonical = CsvParser.canonical(name);
            columns.putIfAbsent(canonical.toLowerCase(Locale.ROOT), canonical);
        }
        List<String> ordered = new ArrayList<>();
        for (String name : CsvParser.TEMPLATE)
            if (columns.remove(name.toLowerCase(Locale.ROOT)) != null) ordered.add(name);
        ordered.addAll(columns.values());
        return ordered;
    }

    public PageResult<Product> pageForStores(
            List<String> storeIds,
            String search,
            String sort,
            boolean sortStore,
            boolean ascending,
            int page,
            int size) {
        long offset = PageResult.offset(page, size);
        if (storeIds.isEmpty()) return new PageResult<>(List.of(), 0, page, size);
        String where = scope(storeIds);
        List<Object> args = new ArrayList<>(storeIds);
        if (!search.isEmpty()) {
            where +=
                    " "
                            + """
                AND (strpos(lower(p.code COLLATE grapple_natural),lower(? COLLATE grapple_natural))>0 OR strpos(lower(p.store_id COLLATE grapple_natural),lower(? COLLATE grapple_natural))>0
                    OR EXISTS (SELECT 1 FROM (
                        SELECT DISTINCT ON (CASE WHEN lower(f.name COLLATE grapple_natural)='item code' THEN 'iten code' ELSE lower(f.name COLLATE grapple_natural) END) f.value
                        FROM json_each_text(p.fields::json) WITH ORDINALITY AS f(name,value,ordinal)
                        ORDER BY CASE WHEN lower(f.name COLLATE grapple_natural)='item code' THEN 'iten code' ELSE lower(f.name COLLATE grapple_natural) END,f.ordinal DESC
                    ) fields WHERE strpos(lower(fields.value COLLATE grapple_natural),lower(? COLLATE grapple_natural))>0))
                """;
            args.add(search);
            args.add(search);
            args.add(search);
        }
        long total = jdbc.queryForObject("SELECT count(*)" + where, Long.class, args.toArray());
        if (offset >= total) return new PageResult<>(List.of(), total, page, size);
        String direction = ascending ? " ASC" : " DESC";
        String order = "p.store_id,p.code";
        if (sortStore)
            order = "p.store_id COLLATE grapple_natural" + direction + ",p.store_id,p.code";
        else if (sort != null) {
            order =
                    """
                COALESCE((SELECT f.value FROM json_each_text(p.fields::json) WITH ORDINALITY AS f(name,value,ordinal)
                    WHERE CASE WHEN lower(f.name COLLATE grapple_natural)='item code' THEN 'iten code' ELSE lower(f.name COLLATE grapple_natural) END=lower(? COLLATE grapple_natural)
                    ORDER BY f.ordinal DESC LIMIT 1),'') COLLATE grapple_natural
                """
                            + direction
                            + ",p.store_id,p.code";
            args.add(CsvParser.canonical(sort));
        }
        args.add(size);
        args.add(offset);
        List<Product> rows =
                jdbc.query(
                        "SELECT p.*" + where + " ORDER BY " + order + " LIMIT ? OFFSET ?",
                        this::map,
                        args.toArray());
        return new PageResult<>(rows, total, page, size);
    }

    public Optional<Product> find(String store, String code) {
        return jdbc
                .query("SELECT * FROM products WHERE store_id=? AND code=?", this::map, store, code)
                .stream()
                .findFirst();
    }

    public boolean exists(String store, String code) {
        Integer count =
                jdbc.queryForObject(
                        "SELECT count(*) FROM products WHERE store_id=? AND code=?",
                        Integer.class,
                        store,
                        code);
        return count != null && count > 0;
    }

    public void mergeAll(String store, List<CsvParser.Row> rows) {
        if (rows.isEmpty()) return;
        // Catalogue changes are serialized by the store row lock and committed with the verified
        // audit result.
        List<Object> args = new ArrayList<>();
        args.add(store);
        rows.forEach(row -> args.add(row.code()));
        Map<String, String> existing = new HashMap<>();
        jdbc.query(
                "SELECT code,fields FROM products WHERE store_id=? AND code IN ("
                        + placeholders(rows.size())
                        + ")",
                rs -> {
                    existing.put(rs.getString("code"), rs.getString("fields"));
                },
                args.toArray());
        String now = Instant.now().toString();
        jdbc.batchUpdate(
                """
            INSERT INTO products(store_id,code,fields,updated) VALUES(?,?,?,?)
            ON CONFLICT(store_id,code) DO UPDATE SET fields=excluded.fields,updated=excluded.updated
            """,
                rows,
                500,
                (statement, row) -> {
                    String previous = existing.get(row.code());
                    Map<String, String> fields =
                            mergeFields(
                                    previous == null ? Map.of() : decode(previous), row.fields());
                    statement.setString(1, store);
                    statement.setString(2, row.code());
                    statement.setString(3, json.writeValueAsString(fields));
                    statement.setString(4, now);
                });
    }

    public void insert(Product product) {
        jdbc.update(
                "INSERT INTO products(store_id,code,fields,updated) VALUES(?,?,?,?)",
                product.store(),
                product.code(),
                json.writeValueAsString(product.data()),
                product.updated());
    }

    public void lockStore(String store) {
        jdbc.queryForObject("SELECT id FROM stores WHERE id=? FOR UPDATE", String.class, store);
    }
}
