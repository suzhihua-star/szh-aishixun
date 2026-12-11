package cn.njuit.data.persistence;

import cn.njuit.data.application.proposal.ProjectUpdateCommand;
import cn.njuit.data.application.proposal.ProposalRow;
import cn.njuit.data.application.proposal.ProposalView;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 建议持久层（AC-18）。
 *
 * <p>实现来源：T040。
 */
@Mapper
public interface ProposalMapper {

    int insertProposal(ProposalRow row);

    void insertEvidence(ProposalRow.EvidenceRow row);

    void insertProject(ProposalRow.ProjectRow row);

    void insertReview(ProposalRow.ReviewRow row);

    int countByYear(@Param("academicYear") String academicYear);

    int updateStatus(@Param("id") long id, @Param("from") String from, @Param("to") String to);

    int markPublished(@Param("id") long id);

    ProposalView findById(@Param("id") long id);

    List<ProposalView> listByYear(@Param("academicYear") String academicYear);

    List<Map<String, Object>> evidence(@Param("proposalId") long proposalId);

    List<Map<String, Object>> evidenceCountByType(@Param("proposalId") long proposalId);

    List<Map<String, Object>> projects(@Param("proposalId") long proposalId);

    int updateProject(@Param("proposalId") long proposalId, @Param("projectId") long projectId,
            @Param("command") ProjectUpdateCommand command);

    Long latestReadySnapshotId();
}
