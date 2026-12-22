package com.grapple.esl.audit;

import com.grapple.esl.auth.UserAccount;
import com.grapple.esl.integration.IntegrationResult;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditRepository {
    private final JdbcTemplate jdbc;
    public AuditRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public void insert(AuditEntry entry) {
        jdbc.update("INSERT INTO audit_logs(id,company_id,store_id,customer,actor,actual_user,filename,product_count,status,created,response,source,http_status,response_body,mode) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            entry.id(),entry.companyId(),entry.store(),entry.customer(),entry.actor(),entry.actualUser(),entry.filename(),entry.count(),entry.status(),entry.created(),entry.response(),entry.source(),entry.httpStatus(),entry.responseBody(),entry.mode());
    }
    public void finish(String id, int count, IntegrationResult result) {
        jdbc.update("UPDATE audit_logs SET product_count=?,status=?,response=?,http_status=?,response_body=?,mode=? WHERE id=?",
            count,result.status(),result.message(),result.httpStatus(),result.responseBody(),result.mode(),id);
    }
    private AuditEntry map(ResultSet rs,int row) throws SQLException {
        return new AuditEntry(rs.getString("id"),rs.getString("company_id"),rs.getString("store_id"),rs.getString("customer"),rs.getString("actor"),rs.getString("actual_user"),rs.getString("filename"),rs.getInt("product_count"),rs.getString("status"),rs.getString("created"),rs.getString("response"),rs.getString("source"),rs.getObject("http_status",Integer.class),rs.getString("response_body"),rs.getString("mode"));
    }
    public List<AuditEntry> findFor(UserAccount user) {
        String sql="SELECT * FROM audit_logs WHERE source IN ('CSV upload','Product create','Product edit')";
        String sort=" ORDER BY created DESC,id DESC";
        if(user.admin()) return jdbc.query(sql+sort,this::map);
        if(user.storeId()!=null) return jdbc.query(sql+" AND company_id=? AND store_id=?"+sort,this::map,user.companyId(),user.storeId());
        return jdbc.query(sql+" AND company_id=?"+sort,this::map,user.companyId());
    }
}
