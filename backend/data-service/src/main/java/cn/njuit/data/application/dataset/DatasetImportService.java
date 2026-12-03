package cn.njuit.data.application.dataset;

import cn.njuit.data.application.ingest.ImportCommand;
import cn.njuit.data.application.ingest.ImportOutcome;
import cn.njuit.data.application.ingest.ImportRow;
import cn.njuit.data.application.ingest.IngestApplicationService;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 智联 2024 数据集整包导入（T076）：可选清空既有主数据后整包入库。
 *
 * <p>与手工导入共用同一条准入/校验/追溯链路（INV-01、INV-07、INV-08），
 * 因此重复上传同一文件会返回既有批次。</p>
 */
@Service
public class DatasetImportService {

    private static final String FILE_NAME = "zhilian-2024.xlsx";

    private final JdbcTemplate jdbcTemplate;
    private final IngestApplicationService ingestService;
    private final ZhilianWorkbookReader reader = new ZhilianWorkbookReader();

    public DatasetImportService(JdbcTemplate jdbcTemplate, IngestApplicationService ingestService) {
        this.jdbcTemplate = jdbcTemplate;
        this.ingestService = ingestService;
    }

    /**
     * 导入整包 xlsx。
     *
     * @param bytes      文件字节
     * @param sourceCode 已授权的数据来源编码（如 ZL2024）
     * @param operatorId 操作人
     * @param replace    是否先清空既有主数据（演示环境替换编造数据时使用）
     */
    @Transactional(rollbackFor = Exception.class)
    public DatasetImportResult importWorkbook(byte[] bytes, String sourceCode, long operatorId,
                                              boolean replace) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("上传文件为空");
        }
        if (replace) {
            clearMasterData();
        }
        ensureRegions();
        List<ImportRow> rows;
        try {
            rows = reader.read(bytes);
        } catch (IOException ex) {
            throw new IllegalStateException("解析 xlsx 失败：" + ex.getMessage(), ex);
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("xlsx 中没有可导入的数据行");
        }
        ImportOutcome outcome = ingestService.importBatch(new ImportCommand(
                sourceCode, FILE_NAME, sha256(bytes), operatorId, rows));
        return new DatasetImportResult(outcome.batchId(), outcome.batchNo(), FILE_NAME,
                rows.size(), outcome.status());
    }

    /** 清空 data_db 的主数据与批次（保留来源登记）；顺序满足外键。 */
    private void clearMasterData() {
        jdbcTemplate.update("DELETE FROM record_version");
        jdbcTemplate.update("DELETE FROM quality_issue");
        jdbcTemplate.update("DELETE FROM job_posting");
        jdbcTemplate.update("DELETE FROM job");
        jdbcTemplate.update("DELETE FROM enterprise");
        jdbcTemplate.update("DELETE FROM import_batch");
    }

    /** 区域字典兜底：270 个城市逐一 INSERT IGNORE（幂等）。 */
    private void ensureRegions() {
        Map<String, String> mapping = ZhilianWorkbookReader.cityProvince();
        for (Map.Entry<String, String> entry : mapping.entrySet()) {
            jdbcTemplate.update("INSERT IGNORE INTO region_dict (city_name, province_name) VALUES (?, ?)",
                    entry.getKey(), entry.getValue());
        }
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                builder.append(Character.forDigit((b >> 4) & 0xF, 16));
                builder.append(Character.forDigit(b & 0xF, 16));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }
}
