package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.data.application.proposal.ProjectUpdateCommand;
import cn.njuit.data.application.proposal.ProposalService;
import cn.njuit.data.application.proposal.ProposalView;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 专业调整建议接口（AC-18）。
 *
 * <p>实现来源：T040。
 */
@RestController
@RequestMapping("/api/v1/proposals")
public class ProposalController {

    private final ProposalService proposalService;

    public ProposalController(ProposalService proposalService) {
        this.proposalService = proposalService;
    }

    @PostMapping("/generate")
    public ApiResponse<List<ProposalView>> generate(@RequestBody GenerateRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        return ApiResponse.ok(proposalService.generateAnnual(request.getAcademicYear(),
                userId == null ? 0L : userId));
    }

    @GetMapping
    public ApiResponse<List<ProposalView>> list(@RequestParam("academicYear") String academicYear) {
        return ApiResponse.ok(proposalService.listByYear(academicYear));
    }

    @GetMapping("/{id}")
    public ApiResponse<ProposalView> detail(@PathVariable Long id) {
        return ApiResponse.ok(proposalService.get(id));
    }

    @PostMapping("/{id}/submit")
    public ApiResponse<Void> submit(@PathVariable Long id) {
        proposalService.submit(id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/review")
    public ApiResponse<Void> review(@PathVariable Long id, @RequestBody ReviewRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        proposalService.review(id, userId == null ? 0L : userId, request.getDecision(), request.getComment());
        return ApiResponse.ok(null);
    }

    @GetMapping("/{id}/evidence")
    public ApiResponse<List<Map<String, Object>>> evidence(@PathVariable Long id) {
        return ApiResponse.ok(proposalService.evidence(id));
    }

    @GetMapping("/{id}/projects")
    public ApiResponse<List<Map<String, Object>>> projects(@PathVariable Long id) {
        return ApiResponse.ok(proposalService.projects(id));
    }

    /** 维护配套项目的负责人、截止日期与执行状态（AC-18）。 */
    @PutMapping("/{proposalId}/projects/{projectId}")
    public ApiResponse<Void> updateProject(@PathVariable Long proposalId, @PathVariable Long projectId,
            @RequestBody ProjectUpdateCommand command) {
        proposalService.updateProject(proposalId, projectId, command);
        return ApiResponse.ok(null);
    }

    /** 生成请求体。 */
    public static class GenerateRequest {

        private String academicYear;

        public String getAcademicYear() {
            return academicYear;
        }

        public void setAcademicYear(String academicYear) {
            this.academicYear = academicYear;
        }
    }

    /** 评审请求体。 */
    public static class ReviewRequest {

        private String decision;
        private String comment;

        public String getDecision() {
            return decision;
        }

        public void setDecision(String decision) {
            this.decision = decision;
        }

        public String getComment() {
            return comment;
        }

        public void setComment(String comment) {
            this.comment = comment;
        }
    }
}
