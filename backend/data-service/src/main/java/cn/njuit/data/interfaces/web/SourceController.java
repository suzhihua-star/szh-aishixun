package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import cn.njuit.data.interfaces.web.dto.AuthorizeRequest;
import cn.njuit.data.interfaces.web.dto.SourceCreateRequest;
import cn.njuit.data.interfaces.web.dto.SourceView;
import cn.njuit.data.persistence.DataSourceMapper;
import cn.njuit.data.persistence.SourceRecord;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 数据来源接口：列表、登记、授权生效（doc/api-contract.md §2）。
 *
 * <p>实现来源：T023。授权登记后来源才允许入库（INV-07）。
 */
@RestController
@RequestMapping("/api/v1/sources")
public class SourceController {

    private final DataSourceMapper dataSourceMapper;

    public SourceController(DataSourceMapper dataSourceMapper) {
        this.dataSourceMapper = dataSourceMapper;
    }

    @GetMapping
    public ApiResponse<List<SourceView>> list() {
        List<SourceView> views = new ArrayList<SourceView>();
        for (SourceRecord record : dataSourceMapper.findAll()) {
            views.add(new SourceView(record));
        }
        return ApiResponse.ok(views);
    }

    @PostMapping
    public ResponseEntity<ApiResponse<SourceView>> create(@RequestBody SourceCreateRequest request) {
        if (isBlank(request.getCode()) || isBlank(request.getName()) || isBlank(request.getType())) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ErrorCode.INVALID_ARGUMENT, "code、name、type 均为必填"));
        }
        SourceRecord record = new SourceRecord();
        record.setSourceCode(request.getCode().trim());
        record.setSourceName(request.getName().trim());
        record.setSourceType(request.getType().trim().toUpperCase());
        record.setAuthorized(false);
        record.setStatus("ACTIVE");
        record.setComplianceNote(request.getComplianceNote());
        try {
            dataSourceMapper.insert(record);
        } catch (DuplicateKeyException e) {
            return ResponseEntity.status(409)
                    .body(ApiResponse.error(ErrorCode.DUPLICATE, "来源编码已存在：" + request.getCode()));
        }
        return ResponseEntity.ok(ApiResponse.ok(new SourceView(dataSourceMapper.findByCode(record.getSourceCode()))));
    }

    @PostMapping("/{id}/authorize")
    public ResponseEntity<ApiResponse<SourceView>> authorize(
            @PathVariable("id") long id,
            @RequestBody(required = false) AuthorizeRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Roles", required = false) String roles) {
        // 权限矩阵里 source_manage 只授予 SYSTEM_ADMIN；网关透传角色后，服务端仍需二次校验（AC-21）。
        if (!hasSystemAdminRole(roles)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error(ErrorCode.ROLE_DENIED, "仅系统管理员可授权数据来源"));
        }
        // INV-01 要求授权可追溯到操作人；没有用户标识时宁可不授权，也不写入 0 号操作人。
        if (userId == null) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error(ErrorCode.ROLE_DENIED, "缺少操作人身份，无法记录授权人"));
        }
        SourceRecord existing = dataSourceMapper.findById(id);
        if (existing == null) {
            return ResponseEntity.status(404)
                    .body(ApiResponse.error(ErrorCode.NOT_FOUND, "来源不存在：" + id));
        }
        String doc = request == null ? null : request.getDocRef();
        dataSourceMapper.authorize(id, doc, LocalDate.now(), userId);
        return ResponseEntity.ok(ApiResponse.ok(new SourceView(dataSourceMapper.findById(id))));
    }

    private static boolean hasSystemAdminRole(String roles) {
        if (roles == null || roles.trim().isEmpty()) {
            return false;
        }
        for (String role : roles.split(",")) {
            if ("SYSTEM_ADMIN".equals(role.trim())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
