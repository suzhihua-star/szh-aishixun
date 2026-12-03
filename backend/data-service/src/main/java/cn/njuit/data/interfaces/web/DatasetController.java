package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.data.application.dataset.DatasetImportResult;
import cn.njuit.data.application.dataset.DatasetImportService;
import java.io.IOException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 数据集整包导入接口（T076）：上传智联 2024 样本 xlsx 即可全量入库。
 *
 * <p>与手工导入共用准入、校验与追溯链路；replace=true 时先清空主数据，
 * 用于把演示期的编造数据整体替换为真实数据集。</p>
 */
@RestController
@RequestMapping("/api/v1/datasets")
public class DatasetController {

    private final DatasetImportService datasetImportService;

    public DatasetController(DatasetImportService datasetImportService) {
        this.datasetImportService = datasetImportService;
    }

    @PostMapping("/zhilian")
    public ApiResponse<DatasetImportResult> importZhilian(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "sourceCode", defaultValue = "ZL2024") String sourceCode,
            @RequestParam(value = "replace", defaultValue = "false") boolean replace,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择要上传的 xlsx 文件");
        }
        try {
            return ApiResponse.ok(datasetImportService.importWorkbook(
                    file.getBytes(), sourceCode, operatorId == null ? 0L : operatorId.longValue(),
                    replace));
        } catch (IOException ex) {
            throw new IllegalStateException("读取上传文件失败：" + ex.getMessage(), ex);
        }
    }
}
