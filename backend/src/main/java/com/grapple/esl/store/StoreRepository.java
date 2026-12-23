package com.grapple.esl.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class StoreRepository {
    private static final String SELECT = "SELECT s.*, c.name AS company FROM stores s JOIN companies c ON c.id=s.company_id";
    private final JdbcTemplate jdbc;
    public StoreRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    private Store map(ResultSet rs, int index) throws SQLException {
        return new Store(rs.getString("id"), rs.getString("company_id"), rs.getString("company"), rs.getString("name"), rs.getString("api_url"), rs.getString("created"));
    }
    public List<Store> findAll() { return jdbc.query(SELECT + " ORDER BY c.name,s.name", this::map); }
    public Optional<Store> find(String id) { return jdbc.query(SELECT + " WHERE s.id=?", this::map, id).stream().findFirst(); }
    public void insert(Store store) { jdbc.update("INSERT INTO stores(id,company_id,name,api_url,created) VALUES(?,?,?,?,?)", store.id(), store.companyId(), store.name(), store.apiUrl(), store.created()); }
    public void updateName(String id, String name) { jdbc.update("UPDATE stores SET name=? WHERE id=?", name, id); }
    public void update(Store store) { jdbc.update("UPDATE stores SET name=?, api_url=? WHERE id=?", store.name(), store.apiUrl(), store.id()); }
}
