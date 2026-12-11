package cn.njuit.data.application.proposal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import cn.njuit.data.persistence.ProposalMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 年度建议服务实现（AC-18）。
 *
 * <p>实现来源：T040。生成规则：每学年 4 类建议各 1 项（课程新增、内容调整、项目清单、
 * 方向调整），每项至少一条依据；评审用 {@code WHERE review_status = ?} 条件更新，
 * 保证状态机不可跳步、并发评审只有一方成功。
 */
@Service
public class ProposalService {

    private static final String[] TYPES = {"ADD_COURSE", "ADJUST_CONTENT", "ADD_PROJECT", "ADJUST_DIRECTION"};
    private static final Set<String> PROJECT_STATUSES =
            new HashSet<>(Arrays.asList("PLANNED", "IN_PROGRESS", "DONE", "CANCELLED"));

    private final ProposalMapper mapper;
    private final ForecastLookupClient forecastLookupClient;

    public ProposalService(ProposalMapper mapper, ForecastLookupClient forecastLookupClient) {
        this.mapper = mapper;
        this.forecastLookupClient = forecastLookupClient;
    }

    @Transactional
    public List<ProposalView> generateAnnual(String academicYear, long proposerId) {
        if (academicYear == null || !academicYear.matches("\\d{4}-\\d{4}")) {
            throw new IllegalArgumentException("学年格式应为 YYYY-YYYY");
        }
        Long statSnapshotId = mapper.latestReadySnapshotId();
        Long forecastResultId = forecastLookupClient.latestPublishedId();
        if (statSnapshotId == null) {
            throw new ProposalEvidenceException("缺少 READY 统计快照，请先生成统计快照");
        }
        if (forecastResultId == null) {
            throw new ProposalEvidenceException("缺少已发布预测结果，请先在人才需求预测页发布预测");
        }

        int base = mapper.countByYear(academicYear);
        List<ProposalView> existing = mapper.listByYear(academicYear);
        Set<String> existingTypes = new HashSet<>();
        for (ProposalView view : existing) {
            existingTypes.add(view.getProposalType());
        }
        int seq = base;
        for (int i = 0; i < TYPES.length; i++) {
            if (existingTypes.contains(TYPES[i])) {
                continue;
            }
            seq++;
            ProposalRow row = new ProposalRow();
            row.setProposalNo(String.format("PROP-%s-%03d", academicYear.replace("-", ""), seq));
            row.setAcademicYear(academicYear);
            row.setProposalType(TYPES[i]);
            row.setTitle(titleOf(TYPES[i], academicYear));
            row.setContent(contentOf(TYPES[i]));
            row.setRationale("基于统计快照 #" + statSnapshotId + " 与预测结果 #" + forecastResultId + " 生成");
            row.setEvidenceStatus("SUFFICIENT");
            row.setReviewStatus("DRAFT");
            row.setProposerId(proposerId);
            row.setVersionNo(1);
            mapper.insertProposal(row);

            mapper.insertEvidence(evidence(row.getId(), statSnapshotId, null, "统计快照佐证"));
            mapper.insertEvidence(evidence(row.getId(), null, forecastResultId, "预测结果佐证"));
            if ("ADD_PROJECT".equals(TYPES[i])) {
                ProposalRow.ProjectRow project = new ProposalRow.ProjectRow();
                project.setProposalId(row.getId());
                project.setItemName(academicYear + " 产教融合项目：产业数据看板");
                project.setDescription("围绕长三角软件服务业的技能需求，建设数据看板与课程案例。");
                project.setDeliverable("看板原型 + 案例包 1 套");
                project.setSortNo(1);
                mapper.insertProject(project);
            }
        }
        return mapper.listByYear(academicYear);
    }

    public List<ProposalView> listByYear(String academicYear) {
        return mapper.listByYear(academicYear);
    }

    public ProposalView get(long proposalId) {
        ProposalView view = mapper.findById(proposalId);
        if (view == null) {
            throw new IllegalArgumentException("建议不存在：" + proposalId);
        }
        return view;
    }

    @Transactional
    public void submit(long proposalId) {
        changeStatus(proposalId, "DRAFT", "SUBMITTED", "只有草稿可提交评审");
    }

    @Transactional
    public void review(long proposalId, long reviewerId, String decision, String comment) {
        String target = targetStatus(decision);
        changeStatus(proposalId, "SUBMITTED", target, "只有已提交的建议可评审（并发或状态已变更）");

        ProposalRow.ReviewRow review = new ProposalRow.ReviewRow();
        review.setProposalId(proposalId);
        review.setReviewerId(reviewerId);
        review.setDecision(decision);
        review.setComment(comment);
        review.setRoundNo(1);
        mapper.insertReview(review);
        if ("APPROVED".equals(target)) {
            mapper.markPublished(proposalId);
        }
    }

    public List<Map<String, Object>> evidence(long proposalId) {
        get(proposalId);
        return mapper.evidence(proposalId);
    }

    public Map<String, Integer> evidenceCountByType(long proposalId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Map<String, Object> row : mapper.evidenceCountByType(proposalId)) {
            Object type = row.get("evidenceType");
            Object count = row.get("countValue");
            if (type != null && count != null) {
                counts.put(String.valueOf(type), ((Number) count).intValue());
            }
        }
        return counts;
    }

    public List<Map<String, Object>> projects(long proposalId) {
        get(proposalId);
        return mapper.projects(proposalId);
    }

    /**
     * 维护配套项目：只允许在原建议下更新，不能跨建议移动。
     *
     * <p>年度建议的配套项目清单需要能落到负责人、截止日期和执行状态；
     * 项目仍属于建议附件，不是独立的项目立项实体。
     */
    @Transactional
    public void updateProject(long proposalId, long projectId, ProjectUpdateCommand command) {
        get(proposalId);
        if (command == null) {
            throw new IllegalArgumentException("配套项目内容不能为空");
        }
        String itemName = trimToNull(command.getItemName());
        if (itemName == null) {
            throw new IllegalArgumentException("配套项目名称不能为空");
        }
        String status = trimToNull(command.getStatus());
        if (status == null) {
            status = "PLANNED";
        }
        if (!PROJECT_STATUSES.contains(status)) {
            throw new IllegalArgumentException("配套项目状态不合法：" + status);
        }
        String dueDate = trimToNull(command.getDueDate());
        if (dueDate != null) {
            try {
                LocalDate.parse(dueDate);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("截止日期格式应为 YYYY-MM-DD");
            }
        }
        command.setItemName(itemName);
        command.setDescription(trimToNull(command.getDescription()));
        command.setDeliverable(trimToNull(command.getDeliverable()));
        command.setDueDate(dueDate);
        command.setStatus(status);

        int updated = mapper.updateProject(proposalId, projectId, command);
        if (updated == 0) {
            throw new IllegalArgumentException("配套项目不存在：" + projectId);
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void changeStatus(long proposalId, String from, String to, String message) {
        int updated = mapper.updateStatus(proposalId, from, to);
        if (updated == 0) {
            throw new IllegalStateException(message);
        }
    }

    private static String targetStatus(String decision) {
        if ("APPROVE".equals(decision)) {
            return "APPROVED";
        }
        if ("REJECT".equals(decision)) {
            return "REJECTED";
        }
        if ("OBSERVE".equals(decision)) {
            return "OBSERVED";
        }
        throw new IllegalArgumentException("未知评审结论：" + decision);
    }

    private static ProposalRow.EvidenceRow evidence(Long proposalId, Long statId, Long forecastId, String note) {
        ProposalRow.EvidenceRow row = new ProposalRow.EvidenceRow();
        row.setProposalId(proposalId);
        row.setEvidenceType(statId != null ? "STAT" : "FORECAST");
        row.setStatSnapshotId(statId);
        row.setForecastResultId(forecastId);
        row.setNote(note);
        return row;
    }

    private static String titleOf(String type, String year) {
        switch (type) {
            case "ADD_COURSE":
                return year + " 建议新增《AI 协同开发实践》课程";
            case "ADJUST_CONTENT":
                return year + " 建议调整《软件工程》课程内容";
            case "ADD_PROJECT":
                return year + " 建议新增产教融合项目清单";
            default:
                return year + " 建议调整专业方向";
        }
    }

    private static String contentOf(String type) {
        switch (type) {
            case "ADD_COURSE":
                return "依据技能需求增长，增设 AI 协同开发实践课程，覆盖提示工程、代码评审与测试生成。";
            case "ADJUST_CONTENT":
                return "将云原生与数据可视化纳入软件工程课程设计。";
            case "ADD_PROJECT":
                return "新增企业真实数据项目，配套案例包与验收标准。";
            default:
                return "在软件工程专业下强化 AI 协同开发方向。";
        }
    }

    /** 便于测试与调用方获取建议编号列表。 */
    public List<String> proposalNos(List<ProposalView> views) {
        List<String> nos = new ArrayList<>();
        for (ProposalView view : views) {
            nos.add(view.getProposalNo());
        }
        return nos;
    }
}
