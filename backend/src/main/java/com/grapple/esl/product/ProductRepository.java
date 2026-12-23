package com.grapple.esl.product;

import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Repository
public class ProductRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    public ProductRepository(JdbcTemplate jdbc,ObjectMapper json) { this.jdbc=jdbc;this.json=json; }
    private Map<String,String> decode(String value) {
        return mergeFields(Map.of(),json.readValue(value,new TypeReference<LinkedHashMap<String,String>>(){}));
    }
    static Map<String,String> mergeFields(Map<String,String> current, Map<String,String> submitted) {
        Map<String,String> fields = new LinkedHashMap<>();
        Map<String,String> names = new HashMap<>();
        for (Map<String,String> source : List.of(current, submitted)) {
            source.forEach((name, value) -> {
                String canonical = CsvParser.canonical(name);
                String established = names.computeIfAbsent(canonical.toLowerCase(Locale.ROOT), key -> canonical);
                fields.put(established, value);
            });
        }
        return fields;
    }
    public List<Product> findForStores(List<String> storeIds) {
        if(storeIds.isEmpty()) return List.of();
        String placeholders=String.join(",",Collections.nCopies(storeIds.size(),"?"));
        return jdbc.query("SELECT * FROM products WHERE store_id IN ("+placeholders+") ORDER BY store_id,code",
            (rs,i)->new Product(rs.getString("store_id"),rs.getString("code"),decode(rs.getString("fields")),rs.getString("updated")),storeIds.toArray());
    }
    public boolean exists(String store,String code) {
        Integer count=jdbc.queryForObject("SELECT count(*) FROM products WHERE store_id=? AND code=?",Integer.class,store,code);
        return count!=null&&count>0;
    }
    public void merge(String store, CsvParser.Row row) {
        // Catalogue changes are serialized by the store row lock.
        List<String> existing=jdbc.query("SELECT fields FROM products WHERE store_id=? AND code=?",(rs,i)->rs.getString(1),store,row.code());
        Map<String,String> fields=mergeFields(existing.isEmpty()?Map.of():decode(existing.getFirst()),row.fields());
        String encoded=json.writeValueAsString(fields), now=Instant.now().toString();
        if(existing.isEmpty()) jdbc.update("INSERT INTO products(store_id,code,fields,updated) VALUES(?,?,?,?)",store,row.code(),encoded,now);
        else jdbc.update("UPDATE products SET fields=?,updated=? WHERE store_id=? AND code=?",encoded,now,store,row.code());
    }
    public void insert(Product product) {
        jdbc.update("INSERT INTO products(store_id,code,fields,updated) VALUES(?,?,?,?)",product.store(),product.code(),json.writeValueAsString(product.data()),product.updated());
    }
    public void lockStore(String store) { jdbc.queryForObject("SELECT id FROM stores WHERE id=? FOR UPDATE",String.class,store); }
}
