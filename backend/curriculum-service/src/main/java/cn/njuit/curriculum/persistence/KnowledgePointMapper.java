package cn.njuit.curriculum.persistence;

import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 知识点目录与技能映射（AC-29）。
 *
 * <p>skill_id 是对 data_db.skill 的逻辑引用（表结构见 db-design.md TABLE-24），
 * curriculum_db 不建跨 schema 外键，也不复制技能主数据；技能名称由前端用
 * /api/v1/skills 目录补齐，避免课程服务反向依赖数据服务。
 */
public interface KnowledgePointMapper {

    List<KnowledgePointRow> findAll(@Param("keyword") String keyword);

    KnowledgePointRow findById(@Param("id") Long id);

    KnowledgePointRow findByCode(@Param("kpCode") String kpCode);

    int insert(@Param("kp") KnowledgePointRow kp);

    List<SkillKpLinkRow> findSkillLinksByKpIds(@Param("kpIds") List<Long> kpIds);

    /** 幂等写入：同一技能与知识点只保留一条映射。 */
    int insertSkillKp(@Param("skillId") Long skillId, @Param("kpId") Long kpId);

    int deleteSkillKp(@Param("skillId") Long skillId, @Param("kpId") Long kpId);
}
