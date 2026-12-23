package com.grapple.esl.audit;

import com.grapple.esl.auth.UserAccount;
import com.grapple.esl.integration.IntegrationResult;
import com.grapple.esl.integration.VusionImportStatusService.ImportStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
public class AuditRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    public AuditRepository(JdbcTemplate jdbc, ObjectMapper json) { this.jdbc=jdbc; this.json=json; }

    public record StatusTarget(String id, String apiUrl, String responseBody, String processingStatus, int attempts) {}

    public void insert(AuditEntry entry) { insert(entry,null); }
    public void insert(AuditEntry entry, String targetApiUrl) {
        String processing = processingStatus(entry.mode(),entry.httpStatus(),entry.responseBody());
        OffsetDateTime due = "Processing".equals(processing) ? OffsetDateTime.now(ZoneOffset.UTC) : null;
        jdbc.update("""
            INSERT INTO audit_logs(id,company_id,store_id,customer,actor,actual_user,filename,product_count,status,created,response,source,
                http_status,response_body,mode,target_api_url,processing_status,processing_next_check_at)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """, entry.id(),entry.companyId(),entry.store(),entry.customer(),entry.actor(),entry.actualUser(),entry.filename(),entry.count(),
            entry.status(),entry.created(),entry.response(),entry.source(),entry.httpStatus(),entry.responseBody(),entry.mode(),targetApiUrl,processing,due);
    }
    public void finish(String id, int count, IntegrationResult result) {
        String processing = processingStatus(result.mode(),result.httpStatus(),result.responseBody());
        OffsetDateTime due = "Processing".equals(processing) ? OffsetDateTime.now(ZoneOffset.UTC) : null;
        jdbc.update("""
            UPDATE audit_logs SET product_count=?,status=?,response=?,http_status=?,response_body=?,mode=?,
                processing_status=?,processing_next_check_at=? WHERE id=?
            """, count,result.status(),result.message(),result.httpStatus(),result.responseBody(),result.mode(),processing,due,id);
    }

    private String processingStatus(String mode, Integer httpStatus, String body) {
        if (!"live".equals(mode) || httpStatus == null || httpStatus < 200 || httpStatus >= 300) return null;
        try {
            String correlation = json.readTree(body).path("correlationId").asText();
            java.util.UUID.fromString(correlation);
            return "Processing";
        } catch (RuntimeException ex) { return "Status unavailable"; }
    }

    private AuditEntry map(ResultSet rs,int row) throws SQLException {
        String result=rs.getString("processing_result");
        var checked=rs.getObject("processing_checked_at",OffsetDateTime.class);
        return new AuditEntry(rs.getString("id"),rs.getString("company_id"),rs.getString("store_id"),rs.getString("customer"),rs.getString("actor"),rs.getString("actual_user"),rs.getString("filename"),rs.getInt("product_count"),rs.getString("status"),rs.getString("created"),rs.getString("response"),rs.getString("source"),rs.getObject("http_status",Integer.class),rs.getString("response_body"),rs.getString("mode"),
            rs.getString("processing_status"),result==null?null:json.readValue(result,ImportStatus.class),checked==null?null:checked.toString(),rs.getString("processing_check_error"));
    }
    public List<AuditEntry> findFor(UserAccount user) {
        String sql="SELECT * FROM audit_logs WHERE source IN ('CSV upload','Product create','Product edit')";
        String sort=" ORDER BY created DESC,id DESC";
        if(user.admin()) return jdbc.query(sql+sort,this::map);
        if(user.storeId()!=null) return jdbc.query(sql+" AND company_id=? AND store_id=?"+sort,this::map,user.companyId(),user.storeId());
        return jdbc.query(sql+" AND company_id=?"+sort,this::map,user.companyId());
    }

    private static final String STATUS_TARGET = """
        SELECT a.id,COALESCE(a.target_api_url,s.api_url) AS api_url,a.response_body,a.processing_status,a.processing_attempts
        FROM audit_logs a LEFT JOIN stores s ON s.id=a.store_id
        WHERE a.mode='live' AND a.http_status BETWEEN 200 AND 299 AND a.response_body IS NOT NULL
        """;
    private StatusTarget mapTarget(ResultSet rs, int index) throws SQLException {
        return new StatusTarget(rs.getString("id"),rs.getString("api_url"),rs.getString("response_body"),
            rs.getString("processing_status"),rs.getInt("processing_attempts"));
    }
    public Optional<StatusTarget> statusTarget(String id) {
        return jdbc.query(STATUS_TARGET+" AND a.id=?",this::mapTarget,id).stream().findFirst();
    }
    public List<StatusTarget> dueForProcessing() {
        return jdbc.query(STATUS_TARGET+" AND a.processing_next_check_at <= CURRENT_TIMESTAMP ORDER BY a.processing_next_check_at LIMIT 10",this::mapTarget);
    }
    public void saveProcessing(StatusTarget target, ImportStatus result, String status, int attempts,
                               OffsetDateTime checkedAt, OffsetDateTime nextCheckAt) {
        jdbc.update("""
            UPDATE audit_logs SET processing_result=?,processing_status=?,processing_checked_at=?,processing_check_error=NULL,
                processing_attempts=?,processing_next_check_at=? WHERE id=?
                AND (processing_checked_at IS NULL OR processing_checked_at <= ?)
                AND (processing_status IS NULL OR processing_status NOT IN ('Success','Failure','Partial success')
                    OR ? IN ('Success','Failure','Partial success'))
            """,json.writeValueAsString(result),status,checkedAt,attempts,nextCheckAt,target.id(),checkedAt,status);
    }
    public void saveProcessingError(StatusTarget target,String status,String error,int attempts,
                                    OffsetDateTime checkedAt,OffsetDateTime nextCheckAt) {
        jdbc.update("""
            UPDATE audit_logs SET processing_status=?,processing_checked_at=?,processing_check_error=?,
                processing_attempts=?,processing_next_check_at=? WHERE id=?
                AND (processing_checked_at IS NULL OR processing_checked_at <= ?)
                AND (processing_status IS NULL OR processing_status NOT IN ('Success','Failure','Partial success')
                    OR processing_status=?)
            """,status,checkedAt,error,attempts,nextCheckAt,target.id(),checkedAt,status);
    }
}
