package cn.njuit.data.application.trace;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单条溯源查询与覆盖版本留存（AC-05、AC-06）。
 *
 * <p>实现来源：T025。
 *
 * <p>版本写入与主表更新处于同一事务：由调用方（IngestApplicationService）保证；
 * 本类只执行 SQL，不自行提交。
 */
@Service
public class PostingTraceService {

    private static final String POSTING_QUERY =
            "SELECT p.id, p.source_id, s.source_code, s.source_name, p.batch_id, b.batch_no,"
                    + " p.imported_at, p.imported_by, p.salary_min, p.salary_max, p.publish_date, p.dedupe_key"
                    + " FROM job_posting p"
                    + " JOIN data_source s ON s.id = p.source_id"
                    + " LEFT JOIN import_batch b ON b.id = p.batch_id"
                    + " WHERE p.id = ?";

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public PostingTraceService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 查询一条招聘记录的来源、批次与历史版本链。
     *
     * @throws IllegalArgumentException 记录不存在（AC-05 的 404 语义）
     */
    public PostingTrace trace(long postingId) {
        List<PostingTrace> rows = jdbcTemplate.query(POSTING_QUERY, new PostingRowMapper(), Long.valueOf(postingId));
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("招聘记录不存在：" + postingId);
        }
        PostingTrace base = rows.get(0);
        return new PostingTrace(base.postingId(), base.sourceId(), base.sourceCode(), base.sourceName(),
                base.batchId(), base.batchNo(), base.importedAt(), base.importedBy(),
                base.salaryMin(), base.salaryMax(), base.publishDate(), base.dedupeKey(),
                versions(postingId));
    }

    /**
     * 覆盖写入前留存旧值快照，生成新的版本号（AC-06）。
     *
     * @param snapshot       覆盖前的字段快照（写入 JSON）
     * @param changedFields  本次变更涉及的字段名
     */
    public void recordOverwrite(long postingId, long batchId, long operatorId,
                                Map<String, Object> snapshot, List<String> changedFields) {
        Integer next = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM record_version"
                        + " WHERE entity_type = 'POSTING' AND entity_id = ?",
                Integer.class, Long.valueOf(postingId));
        jdbcTemplate.update("INSERT INTO record_version (entity_type, entity_id, version_no, snapshot,"
                        + " changed_fields, change_type, batch_id, operator_id)"
                        + " VALUES ('POSTING', ?, ?, ?, ?, 'UPDATE', ?, ?)",
                Long.valueOf(postingId), next, toJson(snapshot), toJson(changedFields),
                Long.valueOf(batchId), Long.valueOf(operatorId));
    }

    /**
     * 读取记录当前的快照，供覆盖写入前做 diff。
     */
    public Map<String, Object> currentSnapshot(long postingId) {
        List<Map<String, Object>> rows = jdbcTemplate.query(
                "SELECT job_id, salary_min, salary_max, batch_id, imported_at, imported_by, import_row_no,"
                        + " status, publish_date FROM job_posting WHERE id = ?",
                (rs, rowNum) -> {
                    Map<String, Object> map = new LinkedHashMap<String, Object>();
                    map.put("job_id", rs.getLong("job_id"));
                    map.put("salary_min", rs.getObject("salary_min"));
                    map.put("salary_max", rs.getObject("salary_max"));
                    map.put("batch_id", rs.getObject("batch_id"));
                    Timestamp importedAt = rs.getTimestamp("imported_at");
                    map.put("imported_at", importedAt == null ? null : importedAt.toLocalDateTime().toString());
                    map.put("imported_by", rs.getObject("imported_by"));
                    map.put("import_row_no", rs.getObject("import_row_no"));
                    map.put("status", rs.getString("status"));
                    java.sql.Date publishDate = rs.getDate("publish_date");
                    map.put("publish_date", publishDate == null ? null : publishDate.toLocalDate().toString());
                    return map;
                }, Long.valueOf(postingId));
        return rows.isEmpty() ? Collections.<String, Object>emptyMap() : rows.get(0);
    }

    private List<PostingVersion> versions(long postingId) {
        return jdbcTemplate.query(
                "SELECT version_no, change_type, changed_fields, operator_id, created_at, snapshot"
                        + " FROM record_version WHERE entity_type = 'POSTING' AND entity_id = ?"
                        + " ORDER BY version_no DESC",
                (rs, rowNum) -> new PostingVersion(
                        Integer.valueOf(rs.getInt("version_no")),
                        rs.getString("change_type"),
                        readFields(rs.getString("changed_fields")),
                        Long.valueOf(rs.getLong("operator_id")),
                        toLocalDateTime(rs.getTimestamp("created_at")),
                        rs.getString("snapshot")),
                Long.valueOf(postingId));
    }

    private List<String> readFields(String json) {
        if (json == null || json.trim().isEmpty()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception ex) {
            throw new IllegalStateException("变更字段不是合法 JSON 数组：" + json, ex);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("快照序列化失败", ex);
        }
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private static final class PostingRowMapper implements RowMapper<PostingTrace> {

        @Override
        public PostingTrace mapRow(ResultSet rs, int rowNum) throws SQLException {
            java.sql.Date publishDate = rs.getDate("publish_date");
            LocalDate date = publishDate == null ? null : publishDate.toLocalDate();
            return new PostingTrace(
                    rs.getLong("id"),
                    rs.getLong("source_id"),
                    rs.getString("source_code"),
                    rs.getString("source_name"),
                    nullableLong(rs, "batch_id"),
                    rs.getString("batch_no"),
                    toLocalDateTime(rs.getTimestamp("imported_at")),
                    nullableLong(rs, "imported_by"),
                    nullableInt(rs, "salary_min"),
                    nullableInt(rs, "salary_max"),
                    date,
                    rs.getString("dedupe_key"),
                    new ArrayList<PostingVersion>());
        }

        private static Long nullableLong(ResultSet rs, String column) throws SQLException {
            long value = rs.getLong(column);
            return rs.wasNull() ? null : Long.valueOf(value);
        }

        private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
            int value = rs.getInt(column);
            return rs.wasNull() ? null : Integer.valueOf(value);
        }
    }
}
