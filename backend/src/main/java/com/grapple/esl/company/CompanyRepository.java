package com.grapple.esl.company;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CompanyRepository {
    private final JdbcTemplate jdbc;

    public CompanyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private Company map(ResultSet rs, int row) throws SQLException {
        return new Company(
                rs.getString("id"),
                rs.getString("name"),
                rs.getString("created"),
                rs.getString("trade_name_arabic"),
                rs.getString("commercial_registration_number"),
                rs.getString("commercial_permit_number"),
                rs.getString("establishment_id"),
                rs.getString("legal_form"),
                rs.getString("business_activity"),
                rs.getObject("registration_date", LocalDate.class),
                rs.getObject("registration_expiry_date", LocalDate.class),
                rs.getBigDecimal("capital_qar"),
                rs.getString("registered_address"),
                rs.getString("contact_email"),
                rs.getString("contact_phone"),
                rs.getBoolean("active"),
                rs.getString("updated"),
                rs.getString("registration_status"));
    }

    public List<Company> findAll() {
        return jdbc.query("SELECT * FROM companies ORDER BY name", this::map);
    }

    public Optional<Company> find(String id) {
        return jdbc.query("SELECT * FROM companies WHERE id=?", this::map, id).stream().findFirst();
    }

    public Optional<Company> findForUpdate(String id) {
        return jdbc.query("SELECT * FROM companies WHERE id=? FOR UPDATE", this::map, id).stream()
                .findFirst();
    }

    public boolean isActive(String id) {
        return id != null
                && Boolean.TRUE.equals(
                        jdbc.queryForObject(
                                "SELECT EXISTS (SELECT 1 FROM companies WHERE id=? AND active AND registration_status='approved')",
                                Boolean.class,
                                id));
    }

    public void insert(Company company) {
        jdbc.update(
                """
            INSERT INTO companies(id,name,created,trade_name_arabic,commercial_registration_number,
                commercial_permit_number,establishment_id,legal_form,business_activity,registration_date,
                registration_expiry_date,capital_qar,registered_address,contact_email,contact_phone,active,updated,registration_status)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,
                company.id(),
                company.name(),
                company.created(),
                company.tradeNameArabic(),
                company.commercialRegistrationNumber(),
                company.commercialPermitNumber(),
                company.establishmentId(),
                company.legalForm(),
                company.businessActivity(),
                company.registrationDate(),
                company.registrationExpiryDate(),
                company.capitalQar(),
                company.registeredAddress(),
                company.contactEmail(),
                company.contactPhone(),
                company.active(),
                company.updated(),
                company.registrationStatus());
    }

    public void update(Company company) {
        jdbc.update(
                """
            UPDATE companies SET name=?,trade_name_arabic=?,commercial_registration_number=?,commercial_permit_number=?,
                establishment_id=?,legal_form=?,business_activity=?,registration_date=?,registration_expiry_date=?,
                capital_qar=?,registered_address=?,contact_email=?,contact_phone=?,updated=? WHERE id=?
            """,
                company.name(),
                company.tradeNameArabic(),
                company.commercialRegistrationNumber(),
                company.commercialPermitNumber(),
                company.establishmentId(),
                company.legalForm(),
                company.businessActivity(),
                company.registrationDate(),
                company.registrationExpiryDate(),
                company.capitalQar(),
                company.registeredAddress(),
                company.contactEmail(),
                company.contactPhone(),
                company.updated(),
                company.id());
    }

    public void review(String id, String decision, String reviewer, String timestamp) {
        jdbc.update(
                "UPDATE companies SET registration_status=?,active=?,reviewed_by=?,reviewed_at=?,updated=? WHERE id=?",
                decision,
                "approved".equals(decision),
                reviewer,
                timestamp,
                timestamp,
                id);
    }

    public void updateStatus(String id, boolean active, String updated) {
        jdbc.update("UPDATE companies SET active=?,updated=? WHERE id=?", active, updated, id);
    }
}
