package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.data.application.masterdata.SkillChangeResult;
import cn.njuit.data.application.masterdata.SkillMaintenanceService;
import cn.njuit.data.persistence.SkillRow;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 技能修正、合并与别名维护接口（AC-10、AC-11）。
 *
 * <p>实现来源：T027。
 */
@RestController
@RequestMapping("/api/v1/skills")
public class SkillController {

    private final SkillMaintenanceService skillMaintenanceService;

    public SkillController(SkillMaintenanceService skillMaintenanceService) {
        this.skillMaintenanceService = skillMaintenanceService;
    }

    /** 技能列表：按状态与关键词过滤，供复核页与合并选择（T052）。 */
    @GetMapping
    public ApiResponse<List<SkillView>> list(@RequestParam(value = "status", required = false) String status,
                                             @RequestParam(value = "keyword", required = false) String keyword) {
        List<SkillRow> rows = skillMaintenanceService.list(status, keyword);
        List<SkillView> views = new ArrayList<SkillView>(rows.size());
        for (SkillRow row : rows) {
            views.add(new SkillView(row.getId(), row.getSkillCode(), row.getSkillName(),
                    row.getSkillType(), row.getStatus(), row.getMergedIntoId(),
                    row.getVersionNo(), row.getAliasCount()));
        }
        return ApiResponse.ok(views);
    }

    /** 修正技能标准名：保留历史值、修正人，并标记受影响统计重算。 */
    @PostMapping("/{id}/rename")
    public ApiResponse<SkillChangeView> rename(@PathVariable("id") long id,
                                               @RequestBody SkillRequests.RenameRequest request,
                                               @RequestHeader(value = "X-User-Id", defaultValue = "0") long operatorId) {
        SkillChangeResult result = skillMaintenanceService.rename(id, request.getNewName(), operatorId);
        return ApiResponse.ok(new SkillChangeView(result));
    }

    /** 合并两个技能标签：引用迁移、别名归并与版本记录同事务。 */
    @PostMapping("/merge")
    public ApiResponse<SkillChangeView> merge(@RequestBody SkillRequests.MergeRequest request,
                                              @RequestHeader(value = "X-User-Id", defaultValue = "0") long operatorId) {
        if (request.getSourceId() == null || request.getTargetId() == null) {
            throw new IllegalArgumentException("sourceId 与 targetId 均不能为空");
        }
        SkillChangeResult result = skillMaintenanceService.merge(
                request.getSourceId().longValue(), request.getTargetId().longValue(), operatorId);
        return ApiResponse.ok(new SkillChangeView(result));
    }

    /** 新增同义别名，重复别名由服务层拒绝。 */
    @PostMapping("/{id}/aliases")
    public ApiResponse<Long> addAlias(@PathVariable("id") long id,
                                      @RequestBody SkillRequests.AliasRequest request,
                                      @RequestHeader(value = "X-User-Id", defaultValue = "0") long operatorId) {
        long aliasId = skillMaintenanceService.addAlias(id, request.getAliasName(),
                request.getAliasType(), operatorId);
        return ApiResponse.ok(Long.valueOf(aliasId));
    }
}
