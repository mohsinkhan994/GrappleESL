package com.grapple.esl.company;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CompanyRepository {
    private final JdbcTemplate jdbc;
    public CompanyRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public List<Company> findAll() { return jdbc.query("SELECT * FROM companies ORDER BY name", (rs, i) -> new Company(rs.getString("id"), rs.getString("name"), rs.getString("created"))); }
    public Optional<Company> find(String id) { return jdbc.query("SELECT * FROM companies WHERE id=?", (rs, i) -> new Company(rs.getString("id"), rs.getString("name"), rs.getString("created")), id).stream().findFirst(); }
    public void insert(Company company) { jdbc.update("INSERT INTO companies(id,name,created) VALUES(?,?,?)", company.id(), company.name(), company.created()); }
}
