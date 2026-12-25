package com.grapple.esl.audit;

import com.grapple.esl.auth.UserAccount;
import com.grapple.esl.common.PageResult;
import com.grapple.esl.integration.IntegrationResult;
import com.grapple.esl.integration.VusionImportStatusService.ImportStatus;
import com.grapple.esl.product.CsvParser.Row;
import tools.jackson.core.type.TypeReference;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
public class AuditRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public AuditRepository(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public record StatusTarget(
            String id,
            String storeId,
            String apiUrl,
            String responseBody,
            String processingStatus,
            int attempts) {}

    public void insert(AuditEntry entry) {
        insert(entry, null);
    }

    public void insert(AuditEntry entry, String targetApiUrl) {
        String processing =
                processingStatus(entry.mode(), entry.httpStatus(), entry.responseBody());
        OffsetDateTime due =
                "Processing".equals(processing) ? OffsetDateTime.now(ZoneOffset.UTC) : null;
        jdbc.update(
                """
            INSERT INTO audit_logs(id,company_id,store_id,customer,actor,actual_user,filename,product_count,status,created,response,source,
                http_status,response_body,mode,target_api_url,processing_status,processing_next_check_at)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,
                entry.id(),
                entry.companyId(),
                entry.store(),
                entry.customer(),
                entry.actor(),
                entry.actualUser(),
                entry.filename(),
                entry.count(),
                entry.status(),
                entry.created(),
                entry.response(),
                entry.source(),
                entry.httpStatus(),
                entry.responseBody(),
                entry.mode(),
                targetApiUrl,
                processing,
                due);
    }

    public boolean hasUnresolved(String storeId) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM audit_logs WHERE store_id=? AND (catalogue_status IN ('pending','review') OR (catalogue_status IS NULL AND processing_status='Processing' AND processing_next_check_at IS NOT NULL)))",
                        Boolean.class,
                        storeId));
    }

    public void stage(String id, List<Row> rows, OffsetDateTime deadline) {
        jdbc.update(
                "UPDATE audit_logs SET catalogue_status='pending',pending_rows=?,product_count=?,dispatch_deadline=? WHERE id=?",
                json.writeValueAsString(rows),
                rows.size(),
                deadline,
                id);
    }

    public List<Row> pendingRows(String id) {
        String rows =
                jdbc.queryForObject(
                        "SELECT pending_rows FROM audit_logs WHERE id=?", String.class, id);
        return rows == null ? List.of() : json.readValue(rows, new TypeReference<List<Row>>() {});
    }

    public void catalogueResult(String id, String status, String note) {
        jdbc.update(
                """
            UPDATE audit_logs SET catalogue_status=?,catalogue_note=?,
                pending_rows=CASE WHEN ? IN ('pending','review') THEN pending_rows ELSE NULL END,
                dispatch_deadline=NULL,
                processing_next_check_at=CASE WHEN ? IN ('pending','review') THEN processing_next_check_at ELSE NULL END
            WHERE id=? AND catalogue_status IN ('pending','review')
            """,
                status,
                note,
                status,
                status,
                id);
    }

    public boolean canDispatch(String id) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM audit_logs WHERE id=? AND status='Pending' AND catalogue_status='pending' AND dispatch_deadline>CURRENT_TIMESTAMP)",
                        Boolean.class,
                        id));
    }

    public void recoverInterrupted() {
        jdbc.update(
                """
            UPDATE audit_logs SET status='Unknown',catalogue_status='review',dispatch_deadline=NULL,
                response='The submission was interrupted before its receipt was saved. Verify it in Vusion before retrying.',
                catalogue_note='Catalogue unchanged. A Company Admin or Super Admin must reconcile this submission.'
            WHERE status='Pending' AND catalogue_status='pending' AND dispatch_deadline <= CURRENT_TIMESTAMP
            """);
    }

    public void finish(String id, int count, IntegrationResult result) {
        String processing =
                processingStatus(result.mode(), result.httpStatus(), result.responseBody());
        OffsetDateTime due =
                "Processing".equals(processing) ? OffsetDateTime.now(ZoneOffset.UTC) : null;
        jdbc.update(
                """
            UPDATE audit_logs SET product_count=?,status=?,response=?,http_status=?,response_body=?,mode=?,
                processing_status=?,processing_next_check_at=?,dispatch_deadline=NULL,
                catalogue_status=CASE WHEN catalogue_status='review' AND ?='Processing' THEN 'pending' ELSE COALESCE(catalogue_status,'unchanged') END,
                catalogue_note=CASE WHEN catalogue_status='review' AND ?='Processing' THEN NULL ELSE catalogue_note END WHERE id=?
            """,
                count,
                result.status(),
                result.message(),
                result.httpStatus(),
                result.responseBody(),
                result.mode(),
                processing,
                due,
                processing,
                processing,
                id);
    }

    private String processingStatus(String mode, Integer httpStatus, String body) {
        if (!"live".equals(mode) || httpStatus == null || httpStatus < 200 || httpStatus >= 300)
            return null;
        try {
            String correlation = json.readTree(body).path("correlationId").asText();
            java.util.UUID.fromString(correlation);
            return "Processing";
        } catch (RuntimeException ex) {
            return "Status unavailable";
        }
    }

    private AuditEntry map(ResultSet rs, int row) throws SQLException {
        String result = rs.getString("processing_result");
        var checked = rs.getObject("processing_checked_at", OffsetDateTime.class);
        return new AuditEntry(
                rs.getString("id"),
                rs.getString("company_id"),
                rs.getString("store_id"),
                rs.getString("customer"),
                rs.getString("actor"),
                rs.getString("actual_user"),
                rs.getString("filename"),
                rs.getInt("product_count"),
                rs.getString("status"),
                rs.getString("created"),
                rs.getString("response"),
                rs.getString("source"),
                rs.getObject("http_status", Integer.class),
                rs.getString("response_body"),
                rs.getString("mode"),
                rs.getString("processing_status"),
                result == null ? null : json.readValue(result, ImportStatus.class),
                checked == null ? null : checked.toString(),
                rs.getString("processing_check_error"),
                rs.getString("catalogue_status"),
                rs.getString("catalogue_note"));
    }

    private static final String COLUMNS =
            "id,company_id,store_id,customer,actor,actual_user,filename,product_count,status,created,response,source,http_status,response_body,mode,processing_status,processing_result,processing_checked_at,processing_check_error,catalogue_status,catalogue_note";
    private static final String ACTIVITY =
            " FROM audit_logs WHERE source IN ('CSV upload','Product create','Product edit')";
    private static final String ORDER = " ORDER BY created DESC,id DESC";
    private static final String EFFECTIVE_STATUS =
            "COALESCE(processing_status,CASE WHEN mode='live' AND status='Accepted' THEN 'Status unavailable' ELSE status END)";
    private static final String PENDING =
            "(catalogue_status='pending' OR "
                    + EFFECTIVE_STATUS
                    + "='Processing' OR status='Pending')";
    private static final String OPEN =
            "(catalogue_status IN ('pending','review') OR status='Pending' OR processing_status='Processing')";

    private record Scope(String where, List<Object> args) {}

    private Scope scope(UserAccount user, String store, String status, String search) {
        StringBuilder where = new StringBuilder(ACTIVITY);
        List<Object> args = new ArrayList<>();
        if (!user.admin()) {
            where.append(" AND company_id=?");
            args.add(user.companyId());
            if (user.storeId() != null) {
                where.append(" AND store_id=?");
                args.add(user.storeId());
            }
        }
        if (!"all".equals(store)) {
            where.append(" AND store_id=?");
            args.add(store);
        }
        if (!"all".equals(status)) {
            where.append(" AND ").append(EFFECTIVE_STATUS).append("=?");
            args.add(status);
        }
        if (!search.isEmpty()) {
            where.append(" ")
                    .append(
                            """
                AND EXISTS (SELECT 1 FROM unnest(ARRAY[filename,actor,customer,store_id,source,
                    CASE WHEN (CASE WHEN jsonb_typeof(processing_result::jsonb->'rejections')='array' THEN jsonb_array_length(processing_result::jsonb->'rejections') ELSE 0 END)>0 THEN
                        (SELECT string_agg(CASE WHEN r->>'line' IS NULL THEN '' ELSE 'Line '||(r->>'line')||': ' END || (r->>'reason'),E'\\n')
                         FROM jsonb_array_elements(processing_result::jsonb->'rejections') r)
                    WHEN COALESCE((processing_result::jsonb->>'invalid')::int,0)>0 THEN 'Vusion reported invalid lines without a detailed reason.'
                """)
                    .append(" WHEN ")
                    .append(EFFECTIVE_STATUS)
                    .append("='Failure' THEN 'Vusion reported a processing failure.'")
                    .append(
                            " WHEN status IN ('Rejected','Validation failed','Failed') THEN response ELSE '' END]) AS value WHERE strpos(lower(value COLLATE grapple_natural),lower(? COLLATE grapple_natural))>0)");
            args.add(search);
        }
        return new Scope(where.toString(), args);
    }

    public Optional<AuditEntry> find(String id) {
        return jdbc
                .query("SELECT " + COLUMNS + " FROM audit_logs WHERE id=?", this::map, id)
                .stream()
                .findFirst();
    }

    public Optional<AuditEntry> findFor(UserAccount user, String id) {
        Scope scope = scope(user, "all", "all", "");
        scope.args().add(id);
        return jdbc
                .query(
                        "SELECT " + COLUMNS + scope.where() + " AND id=?",
                        this::map,
                        scope.args().toArray())
                .stream()
                .findFirst();
    }

    public List<AuditEntry> findFor(UserAccount user) {
        return findFor(user, "all", "all", "");
    }

    public List<AuditEntry> findFor(UserAccount user, String store, String status, String search) {
        Scope scope = scope(user, store, status, search);
        return jdbc.query(
                "SELECT " + COLUMNS + scope.where() + ORDER, this::map, scope.args().toArray());
    }

    public PageResult<AuditEntry> page(
            UserAccount user, String store, String status, String search, int page, int size) {
        long offset = PageResult.offset(page, size);
        Scope scope = scope(user, store, status, search);
        long total =
                jdbc.queryForObject(
                        "SELECT count(*)" + scope.where(), Long.class, scope.args().toArray());
        if (offset >= total) return new PageResult<>(List.of(), total, page, size);
        scope.args().add(size);
        scope.args().add(offset);
        return new PageResult<>(
                jdbc.query(
                        "SELECT " + COLUMNS + scope.where() + ORDER + " LIMIT ? OFFSET ?",
                        this::map,
                        scope.args().toArray()),
                total,
                page,
                size);
    }

    public record OpenSubmission(
            String id,
            String store,
            String status,
            String processingStatus,
            String catalogueStatus) {}

    public record Monitor(
            long catalogueRevision,
            List<OpenSubmission> open,
            AuditEntry notice,
            AuditEntry detail) {}

    public Monitor monitor(UserAccount user, String noticeId, String detailId) {
        Scope scope = scope(user, "all", "all", "");
        List<OpenSubmission> open =
                jdbc.query(
                        "SELECT id,store_id,status,processing_status,catalogue_status"
                                + scope.where()
                                + " AND "
                                + OPEN,
                        (rs, row) ->
                                new OpenSubmission(
                                        rs.getString(1),
                                        rs.getString(2),
                                        rs.getString(3),
                                        rs.getString(4),
                                        rs.getString(5)),
                        scope.args().toArray());
        long revision =
                jdbc.queryForObject(
                        "SELECT count(*)" + scope.where() + " AND catalogue_status='applied'",
                        Long.class,
                        scope.args().toArray());
        AuditEntry notice = noticeId == null ? null : findFor(user, noticeId).orElse(null);
        AuditEntry detail =
                detailId == null
                        ? null
                        : detailId.equals(noticeId) ? notice : findFor(user, detailId).orElse(null);
        return new Monitor(revision, open, notice, detail);
    }

    public record Totals(long submissions, long successful, long pending, long failures) {}

    public record DayCount(LocalDate date, long count) {}

    public record Overview(Totals totals, List<DayCount> days, List<AuditEntry> recent) {}

    public Overview overview(UserAccount user, ZoneId zone) {
        Scope scope = scope(user, "all", "all", "");
        Totals totals =
                jdbc.queryForObject(
                        "SELECT count(*),count(*) FILTER(WHERE "
                                + EFFECTIVE_STATUS
                                + "='Success'),count(*) FILTER(WHERE "
                                + PENDING
                                + ")"
                                + scope.where()
                                + " AND mode='live'",
                        (rs, row) ->
                                new Totals(
                                        rs.getLong(1),
                                        rs.getLong(2),
                                        rs.getLong(3),
                                        Math.max(0, rs.getLong(1) - rs.getLong(2) - rs.getLong(3))),
                        scope.args().toArray());
        LocalDate today = LocalDate.now(zone), start = today.minusDays(6), end = today.plusDays(1);
        List<Object> dates = new ArrayList<>();
        dates.add(zone.getId());
        dates.addAll(scope.args());
        dates.add(start.minusDays(1).toString());
        dates.add(end.plusDays(1).toString());
        Map<LocalDate, Long> counts = new HashMap<>();
        jdbc.query(
                "SELECT timezone(?,created::timestamptz)::date AS day,count(*)"
                        + scope.where()
                        + " AND mode='live' AND created>=? AND created<? GROUP BY day",
                rs -> {
                    counts.put(rs.getObject(1, LocalDate.class), rs.getLong(2));
                },
                dates.toArray());
        List<DayCount> days =
                start.datesUntil(end)
                        .map(day -> new DayCount(day, counts.getOrDefault(day, 0L)))
                        .toList();
        List<AuditEntry> recent =
                jdbc.query(
                        "SELECT " + COLUMNS + scope.where() + ORDER + " LIMIT 5",
                        this::map,
                        scope.args().toArray());
        return new Overview(totals, days, recent);
    }

    private static final String STATUS_TARGET =
            """
        SELECT a.id,a.store_id,COALESCE(a.target_api_url,s.api_url) AS api_url,a.response_body,a.processing_status,a.processing_attempts
        FROM audit_logs a LEFT JOIN stores s ON s.id=a.store_id
        WHERE a.mode='live' AND a.http_status BETWEEN 200 AND 299 AND a.response_body IS NOT NULL
        """;

    private StatusTarget mapTarget(ResultSet rs, int index) throws SQLException {
        return new StatusTarget(
                rs.getString("id"),
                rs.getString("store_id"),
                rs.getString("api_url"),
                rs.getString("response_body"),
                rs.getString("processing_status"),
                rs.getInt("processing_attempts"));
    }

    public Optional<StatusTarget> statusTarget(String id) {
        return jdbc.query(STATUS_TARGET + " AND a.id=?", this::mapTarget, id).stream().findFirst();
    }

    public Optional<StatusTarget> dueStatusTarget(String id) {
        return jdbc
                .query(
                        STATUS_TARGET
                                + " AND a.id=? AND a.processing_next_check_at <= CURRENT_TIMESTAMP",
                        this::mapTarget,
                        id)
                .stream()
                .findFirst();
    }

    public List<StatusTarget> dueForProcessing() {
        return jdbc.query(
                STATUS_TARGET
                        + " AND a.processing_next_check_at <= CURRENT_TIMESTAMP ORDER BY a.processing_next_check_at LIMIT 10",
                this::mapTarget);
    }

    public boolean saveProcessing(
            StatusTarget target,
            ImportStatus result,
            String status,
            int attempts,
            OffsetDateTime checkedAt,
            OffsetDateTime nextCheckAt) {
        return jdbc.update(
                        """
            UPDATE audit_logs SET processing_result=?,processing_status=?,processing_checked_at=?,processing_check_error=NULL,
                processing_attempts=?,processing_next_check_at=? WHERE id=?
                AND (processing_checked_at IS NULL OR processing_checked_at <= ?)
                AND (processing_status IS NULL OR processing_status NOT IN ('Success','Failure','Partial success')
                    OR ? IN ('Success','Failure','Partial success'))
            """,
                        json.writeValueAsString(result),
                        status,
                        checkedAt,
                        attempts,
                        nextCheckAt,
                        target.id(),
                        checkedAt,
                        status)
                > 0;
    }

    public boolean saveProcessingError(
            StatusTarget target,
            String status,
            String error,
            int attempts,
            OffsetDateTime checkedAt,
            OffsetDateTime nextCheckAt) {
        return jdbc.update(
                        """
            UPDATE audit_logs SET processing_status=?,processing_checked_at=?,processing_check_error=?,
                processing_attempts=?,processing_next_check_at=? WHERE id=?
                AND (processing_checked_at IS NULL OR processing_checked_at <= ?)
                AND (processing_status IS NULL OR processing_status NOT IN ('Success','Failure','Partial success')
                    OR processing_status=?)
            """,
                        status,
                        checkedAt,
                        error,
                        attempts,
                        nextCheckAt,
                        target.id(),
                        checkedAt,
                        status)
                > 0;
    }
}
