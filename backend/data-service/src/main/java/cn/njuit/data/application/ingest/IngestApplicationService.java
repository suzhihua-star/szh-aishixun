package cn.njuit.data.application.ingest;

import cn.njuit.common.web.ErrorCode;
import cn.njuit.data.domain.ingest.AuthorizationDecision;
import cn.njuit.data.domain.ingest.DataSource;
import cn.njuit.data.domain.ingest.DedupPolicy;
import cn.njuit.data.domain.ingest.ImportIdempotencyPolicy;
import cn.njuit.data.domain.ingest.PostingFingerprint;
import cn.njuit.data.domain.ingest.SourceAuthorizationPolicy;
import cn.njuit.data.domain.ingest.SourceStatus;
import cn.njuit.data.domain.ingest.SourceType;
import cn.njuit.data.persistence.DataSourceMapper;
import cn.njuit.data.persistence.ImportBatchMapper;
import cn.njuit.data.persistence.ImportBatchRecord;
import cn.njuit.data.persistence.SourceRecord;
import cn.njuit.data.application.trace.PostingTraceService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 导入应用服务：准入门禁、整批校验、批次与主数据写入在同一事务内完成（AC-01）。
 *
 * <p>实现来源：T023。
 *
 * <p>事务边界：整个方法一个事务；任一行或任一步失败抛出运行时异常，批次与已写入行一并回滚，
 * 不会留下半批数据。Mapper 只做单条 SQL，不自行提交。
 */
@Service
public class IngestApplicationService {

    private static final DateTimeFormatter BATCH_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final AtomicLong SEQUENCE = new AtomicLong();

    private final DataSourceMapper dataSourceMapper;
    private final ImportBatchMapper importBatchMapper;
    private final JdbcTemplate jdbcTemplate;
    private final PostingTraceService postingTraceService;
    private final OverwriteReviewService overwriteReviewService;
    private final ReviewGateway reviewGateway;
    private final SourceAuthorizationPolicy authorizationPolicy = new SourceAuthorizationPolicy();
    private final DedupPolicy dedupPolicy = new DedupPolicy();
    private final ImportIdempotencyPolicy idempotencyPolicy = new ImportIdempotencyPolicy();

    public IngestApplicationService(DataSourceMapper dataSourceMapper,
                                    ImportBatchMapper importBatchMapper,
                                    JdbcTemplate jdbcTemplate,
                                    PostingTraceService postingTraceService,
                                    OverwriteReviewService overwriteReviewService,
                                    ReviewGateway reviewGateway) {
        this.dataSourceMapper = dataSourceMapper;
        this.importBatchMapper = importBatchMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.postingTraceService = postingTraceService;
        this.overwriteReviewService = overwriteReviewService;
        this.reviewGateway = reviewGateway;
    }

    /**
     * 提交一批导入数据。
     *
     * @throws ImportRejectedException 来源未通过准入、来源不存在或任一行校验失败（整批不落库）
     */
    @Transactional
    public ImportOutcome importBatch(ImportCommand command) {
        if (command == null || command.rows().isEmpty()) {
            throw new ImportRejectedException(ErrorCode.INVALID_ARGUMENT, "没有可导入的数据行");
        }
        SourceRecord record = dataSourceMapper.findByCode(command.sourceCode());
        if (record == null) {
            throw new ImportRejectedException(ErrorCode.NOT_FOUND, "数据来源不存在：" + command.sourceCode());
        }
        AuthorizationDecision decision = authorizationPolicy.evaluate(toDomain(record), LocalDate.now());
        if (!decision.allowed()) {
            throw new ImportRejectedException(decision.errorCode(),
                    "来源未通过准入校验：" + decision.denial());
        }

        List<String> errors = validate(command.rows());
        if (!errors.isEmpty()) {
            throw new ImportRejectedException(ErrorCode.INVALID_ARGUMENT,
                    "数据校验未通过，整批未入库：" + String.join("；", errors));
        }

        LocalDateTime now = LocalDateTime.now();
        ImportBatchRecord batch = new ImportBatchRecord();
        batch.setBatchNo(nextBatchNo());
        batch.setSourceId(record.getId());
        batch.setImportMode("TEMPLATE");
        batch.setFileName(command.fileName());
        batch.setFileHash(command.fileHash());
        batch.setTotalRows(command.rows().size());
        batch.setSuccessRows(0);
        batch.setFailedRows(0);
        batch.setStatus("VALIDATING");
        batch.setOperatorId(command.operatorId());
        try {
            importBatchMapper.insert(batch);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            // INV-08：同一来源的同一文件只入库一次；重复提交返回既有批次，不报错。
            ImportBatchRecord existing = importBatchMapper.findBySourceAndHash(
                    record.getId(), command.fileHash());
            if (existing == null) {
                throw duplicate;
            }
            // 交策略显式裁决，避免隐式依赖「撞唯一键」这一副作用（AC-23）。
            if (idempotencyPolicy.decide(Long.valueOf(existing.getId()), record.getSourceCode(),
                    command.fileHash()) != ImportIdempotencyPolicy.Decision.REUSE) {
                throw duplicate;
            }
            return new ImportOutcome(existing.getId(), existing.getBatchNo(), existing.getStatus(),
                    existing.getSuccessRows(), existing.getFailedRows(),
                    Collections.singletonList("同一来源同一文件已入库，返回既有批次（INV-08）"));
        }
        if (batch.getId() == null) {
            throw new IllegalStateException("批次创建失败：未取得自增主键");
        }

        // INV-10：命中既有记录的写入先进入复核暂存，复核通过前不改动原数据。
        List<OverwriteCandidate> candidates = new ArrayList<OverwriteCandidate>();
        for (ImportRow row : command.rows()) {
            String dedupeKey = dedupPolicy.dedupeKey(new PostingFingerprint(
                    row.enterpriseName(), row.jobName(), row.city(), row.publishDate()));
            Long existing = findPostingId(dedupeKey, record.getId());
            if (existing != null) {
                candidates.add(new OverwriteCandidate(existing.longValue(), row));
            }
        }
        if (!candidates.isEmpty()) {
            overwriteReviewService.capture(batch.getId(), candidates);
            importBatchMapper.updateResult(batch.getId(), "REVIEWING", 0, 0,
                    "覆盖导入待复核（INV-10）");
            boolean reviewCreated = reviewGateway.requestReview(batch.getId(),
                    command.operatorId(), candidates.size());
            List<String> notes = new ArrayList<String>();
            notes.add("覆盖导入已进入复核，复核通过前原数据保持不变（INV-10）");
            if (!reviewCreated) {
                notes.add("复核单创建失败，请稍后重试或在系统服务恢复后重新提交");
            }
            return new ImportOutcome(batch.getId(), batch.getBatchNo(), "REVIEWING", 0, 0, notes);
        }

        for (ImportRow row : command.rows()) {
            insertRow(command, record, batch.getId(), row, Timestamp.valueOf(now));
        }

        importBatchMapper.updateResult(batch.getId(), "IMPORTED", command.rows().size(), 0, null);
        return new ImportOutcome(batch.getId(), batch.getBatchNo(), "IMPORTED",
                command.rows().size(), 0, Collections.<String>emptyList());
    }

    private List<String> validate(List<ImportRow> rows) {
        List<String> errors = new ArrayList<String>();
        for (ImportRow row : rows) {
            String prefix = "第" + row.rowNo() + "行：";
            if (isBlank(row.enterpriseName())) {
                errors.add(prefix + "企业名称为空");
            }
            if (isBlank(row.jobName())) {
                errors.add(prefix + "岗位名称为空");
            }
            if (isBlank(row.province()) || isBlank(row.city())) {
                errors.add(prefix + "省市不完整");
            }
            if (row.publishDate() == null) {
                errors.add(prefix + "发布日期为空");
            }
            if (row.salaryMin() != null && row.salaryMax() != null && row.salaryMin() > row.salaryMax()) {
                errors.add(prefix + "薪资下限大于上限");
            }
        }
        return errors;
    }

    private void insertRow(ImportCommand command, SourceRecord source, long batchId, ImportRow row,
                           Timestamp importedAt) {
        String dedupeKey = dedupPolicy.dedupeKey(new PostingFingerprint(
                row.enterpriseName(), row.jobName(), row.city(), row.publishDate()));
        Long existing = findPostingId(dedupeKey, source.getId());
        if (existing != null) {
            overwrite(command, source, batchId, row, importedAt, dedupeKey, existing.longValue());
            return;
        }

        // 同一批数据里同企业/同岗位会重复出现，复用已有主数据行而不是逐行新建。
        String nameNorm = normalize(row.enterpriseName());
        Long enterpriseId = findEnterpriseId(nameNorm, source.getId());
        if (enterpriseId == null) {
            enterpriseId = Long.valueOf(insert("INSERT INTO enterprise (enterprise_name, region_province,"
                            + " region_city, source_id, batch_id, imported_at, imported_by, name_norm,"
                            + " data_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE')",
                    row.enterpriseName(), row.province(), row.city(), source.getId(), batchId,
                    importedAt, command.operatorId(), nameNorm));
        }

        String jobNorm = normalize(row.jobName());
        Long jobId = findJobId(enterpriseId.longValue(), jobNorm);
        if (jobId == null) {
            jobId = Long.valueOf(insert("INSERT INTO job (enterprise_id, job_name, job_name_norm, description,"
                            + " region_province, region_city, source_id, batch_id, imported_at, imported_by,"
                            + " data_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE')",
                    enterpriseId, row.jobName(), jobNorm, row.description(), row.province(), row.city(),
                    source.getId(), batchId, importedAt, command.operatorId()));
        }

        Integer publishYear = row.publishDate() == null ? null : Integer.valueOf(row.publishDate().getYear());
        insert("INSERT INTO job_posting (job_id, external_id, source_id, batch_id, region_province,"
                        + " region_city, education, education_raw, experience_min, experience_max,"
                        + " experience_raw, posting_type, job_category, salary_min, salary_max, publish_date,"
                        + " publish_year, dedupe_key, imported_at, imported_by, import_row_no, status)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE')",
                jobId, row.externalId(), source.getId(), batchId, row.province(), row.city(),
                row.education() == null ? "UNLIMITED" : row.education(), row.educationRaw(),
                row.experienceMin(), row.experienceMax(), row.experienceRaw(),
                row.postingType() == null ? "OTHER" : row.postingType(), row.jobCategory(),
                row.salaryMin(), row.salaryMax(),
                row.publishDate() == null ? null : java.sql.Date.valueOf(row.publishDate()),
                publishYear, dedupeKey, importedAt, command.operatorId(), Integer.valueOf(row.rowNo()));
    }

    private Long findEnterpriseId(String nameNorm, long sourceId) {
        List<Long> ids = jdbcTemplate.query("SELECT id FROM enterprise WHERE name_norm = ?"
                        + " AND source_id = ? ORDER BY id ASC LIMIT 1",
                (rs, rowNum) -> Long.valueOf(rs.getLong("id")), nameNorm,
                Long.valueOf(sourceId));
        return ids.isEmpty() ? null : ids.get(0);
    }

    private Long findJobId(long enterpriseId, String jobNorm) {
        List<Long> ids = jdbcTemplate.query("SELECT id FROM job WHERE enterprise_id = ?"
                        + " AND job_name_norm = ? ORDER BY id ASC LIMIT 1",
                (rs, rowNum) -> Long.valueOf(rs.getLong("id")), Long.valueOf(enterpriseId), jobNorm);
        return ids.isEmpty() ? null : ids.get(0);
    }

    /**
     * 覆盖写入：先留存旧值快照（AC-06 / INV-06），再更新当前生效行，不新增岗位行。
     */
    private void overwrite(ImportCommand command, SourceRecord source, long batchId, ImportRow row,
                           Timestamp importedAt, String dedupeKey, long postingId) {
        java.util.Map<String, Object> old = postingTraceService.currentSnapshot(postingId);
        List<String> changed = new ArrayList<String>();
        collectIfChanged(changed, old, "salary_min", row.salaryMin());
        collectIfChanged(changed, old, "salary_max", row.salaryMax());
        changed.add("batch_id");
        changed.add("imported_at");
        changed.add("imported_by");
        changed.add("import_row_no");
        postingTraceService.recordOverwrite(postingId, batchId, command.operatorId(), old, changed);
        jdbcTemplate.update("UPDATE job_posting SET salary_min = ?, salary_max = ?, batch_id = ?,"
                        + " imported_at = ?, imported_by = ?, import_row_no = ?, status = 'ACTIVE'"
                        + " WHERE id = ?",
                row.salaryMin(), row.salaryMax(), Long.valueOf(batchId), importedAt,
                Long.valueOf(command.operatorId()), Integer.valueOf(row.rowNo()), Long.valueOf(postingId));
    }

    private void collectIfChanged(List<String> changed, java.util.Map<String, Object> old,
                                  String field, Integer newValue) {
        Object previous = old.get(field);
        if (previous == null || !previous.equals(newValue)) {
            changed.add(field);
        }
    }

    private Long findPostingId(String dedupeKey, long sourceId) {
        List<Long> ids = jdbcTemplate.query(
                "SELECT id FROM job_posting WHERE dedupe_key = ? AND source_id = ? ORDER BY id ASC LIMIT 1",
                (rs, rowNum) -> Long.valueOf(rs.getLong("id")), dedupeKey, Long.valueOf(sourceId));
        return ids.isEmpty() ? null : ids.get(0);
    }

    private long insert(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("写入失败：未取得自增主键");
        }
        return key.longValue();
    }

    private DataSource toDomain(SourceRecord record) {
        SourceType type = SourceType.valueOf(record.getSourceType());
        SourceStatus status = SourceStatus.valueOf(record.getStatus());
        return new DataSource(record.getSourceCode(), record.getSourceName(), type,
                record.isAuthorized(), record.getAuthorizationDate(), status, record.getComplianceNote());
    }

    private static String nextBatchNo() {
        return "IMP" + LocalDateTime.now().format(BATCH_TIME)
                + String.format("%04d", SEQUENCE.incrementAndGet() % 10000);
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
