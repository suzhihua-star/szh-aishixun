package cn.njuit.data.application.masterdata;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 主数据浏览：按关键字列出招聘需求，供「主数据」页选择后再查看溯源（AC-05）。
 */
@Service
public class PostingQueryService {

    private static final String SQL =
            "SELECT p.id, e.enterprise_name, j.job_name,"
                    + " CONCAT(COALESCE(p.region_province, ''), '/', COALESCE(p.region_city, '')) AS city,"
                    + " DATE_FORMAT(p.publish_date, '%Y-%m-%d') AS publish_date,"
                    + " s.source_code, s.source_name, b.batch_no"
                    + " FROM job_posting p"
                    + " JOIN job j ON j.id = p.job_id"
                    + " JOIN enterprise e ON e.id = j.enterprise_id"
                    + " JOIN data_source s ON s.id = p.source_id"
                    + " LEFT JOIN import_batch b ON b.id = p.batch_id"
                    + " WHERE (? = '' OR e.enterprise_name LIKE CONCAT('%', ?, '%')"
                    + "        OR j.job_name LIKE CONCAT('%', ?, '%'))"
                    + " ORDER BY p.id DESC LIMIT ?";

    private final JdbcTemplate jdbc;

    public PostingQueryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<PostingSummary> list(String keyword, int limit) {
        String kw = keyword == null ? "" : keyword.trim();
        int capped = Math.max(1, Math.min(limit, 200));
        return jdbc.query(SQL, new Object[] {kw, kw, kw, capped}, (rs, rowNum) -> {
            PostingSummary row = new PostingSummary();
            row.setId(rs.getLong("id"));
            row.setEnterpriseName(rs.getString("enterprise_name"));
            row.setJobName(rs.getString("job_name"));
            row.setCity(rs.getString("city"));
            row.setPublishDate(rs.getString("publish_date"));
            row.setSourceCode(rs.getString("source_code"));
            row.setSourceName(rs.getString("source_name"));
            row.setBatchNo(rs.getString("batch_no"));
            return row;
        });
    }
}
