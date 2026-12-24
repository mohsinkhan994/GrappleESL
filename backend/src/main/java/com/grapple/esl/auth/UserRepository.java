package com.grapple.esl.auth;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {
    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private UserAccount map(ResultSet rs, int row) throws SQLException {
        return new UserAccount(
                rs.getString("id"),
                rs.getString("email"),
                rs.getString("name"),
                rs.getString("initials"),
                rs.getString("role"),
                rs.getString("company_id"),
                rs.getString("store_id"),
                rs.getString("password_hash"),
                rs.getBoolean("disabled"),
                rs.getInt("failed_attempts"),
                rs.getLong("locked_until"));
    }

    public Optional<UserAccount> find(String id) {
        return jdbc.query("SELECT * FROM users WHERE id=?", this::map, id).stream().findFirst();
    }

    public Optional<UserAccount> findByEmail(String email) {
        return jdbc
                .query(
                        "SELECT * FROM users WHERE email=? AND NOT registration_released",
                        this::map,
                        email)
                .stream()
                .findFirst();
    }

    public List<UserAccount> findForCompany(String companyId) {
        return jdbc.query(
                "SELECT * FROM users WHERE company_id=? ORDER BY name,email", this::map, companyId);
    }

    public List<UserAccount> findAll() {
        return jdbc.query("SELECT * FROM users ORDER BY name,email", this::map);
    }

    public void setDisabled(String id, boolean disabled) {
        jdbc.update("UPDATE users SET disabled=? WHERE id=?", disabled, id);
    }

    public void releaseCompanyRegistration(String companyId) {
        revokeCompanySessions(companyId);
        jdbc.update(
                "UPDATE users SET disabled=TRUE,registration_released=TRUE WHERE company_id=? AND role<>'admin'",
                companyId);
    }

    public void revokeUserSessions(String id) {
        jdbc.update("DELETE FROM auth_sessions WHERE user_id=?", id);
    }

    public void insert(UserAccount user) {
        jdbc.update(
                "INSERT INTO users(id,email,name,initials,role,company_id,store_id,password_hash,disabled,failed_attempts,locked_until) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                user.id(),
                user.email(),
                user.name(),
                user.initials(),
                user.role(),
                user.companyId(),
                user.storeId(),
                user.passwordHash(),
                user.disabled(),
                user.failedAttempts(),
                user.lockedUntil());
    }

    public void failed(String id, long now) {
        jdbc.update(
                "UPDATE users SET failed_attempts=CASE WHEN locked_until>0 THEN 1 ELSE failed_attempts+1 END, locked_until=CASE WHEN locked_until>0 THEN 0 WHEN failed_attempts+1>=5 THEN ? ELSE 0 END WHERE id=? AND locked_until<=?",
                now + 300000,
                id,
                now);
    }

    public boolean resetFailuresForLogin(String id, String expectedHash) {
        return jdbc.update(
                        """
                UPDATE users SET failed_attempts=0, locked_until=0
                WHERE id=? AND password_hash=? AND NOT disabled
                """,
                        id,
                        expectedHash)
                == 1;
    }

    public boolean replacePassword(String id, String expectedHash, String newHash) {
        return jdbc.update(
                        """
                UPDATE users SET password_hash=?, failed_attempts=0, locked_until=0
                WHERE id=? AND password_hash=? AND NOT disabled
                """,
                        newHash,
                        id,
                        expectedHash)
                == 1;
    }

    public void lockForInitialAdmin() {
        jdbc.execute("LOCK TABLE users IN SHARE ROW EXCLUSIVE MODE");
    }

    public boolean hasSuperAdmin() {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM users WHERE role='admin')", Boolean.class));
    }

    public void createSession(String id, String user, long expires) {
        jdbc.update(
                "DELETE FROM auth_sessions WHERE expires_at<=?", System.currentTimeMillis() / 1000);
        jdbc.update(
                "INSERT INTO auth_sessions(id,user_id,expires_at) VALUES(?,?,?)",
                id,
                user,
                expires);
    }

    public boolean sessionActive(String id, String user, long now) {
        Integer count =
                jdbc.queryForObject(
                        "SELECT count(*) FROM auth_sessions WHERE id=? AND user_id=? AND expires_at>?",
                        Integer.class,
                        id,
                        user,
                        now);
        return count != null && count > 0;
    }

    public void revokeCompanySessions(String companyId) {
        jdbc.update(
                "DELETE FROM auth_sessions WHERE user_id IN (SELECT id FROM users WHERE company_id=? AND role <> 'admin')",
                companyId);
    }

    public void revoke(String id, String user) {
        jdbc.update("DELETE FROM auth_sessions WHERE id=? AND user_id=?", id, user);
    }
}
