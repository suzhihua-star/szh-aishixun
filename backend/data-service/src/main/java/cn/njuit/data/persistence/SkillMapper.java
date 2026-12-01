package cn.njuit.data.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 技能主数据与别名的持久化接口（TABLE-06 / TABLE-07）。
 *
 * <p>实现来源：T027。
 */
@Mapper
public interface SkillMapper {

    SkillRecord findById(@Param("id") long id);

    SkillRecord findByName(@Param("name") String name);

    List<SkillRow> findAll(@Param("status") String status, @Param("keyword") String keyword);

    int updateName(@Param("id") long id, @Param("name") String name,
                   @Param("versionNo") int versionNo);

    int markMerged(@Param("id") long id, @Param("mergedIntoId") long mergedIntoId,
                   @Param("versionNo") int versionNo);

    List<String> findAliasNames(@Param("skillId") long skillId);

    int countAlias(@Param("skillId") long skillId, @Param("aliasName") String aliasName);

    int insertAlias(@Param("skillId") long skillId, @Param("aliasName") String aliasName,
                    @Param("aliasType") String aliasType, @Param("mergeSource") String mergeSource,
                    @Param("operatorId") long operatorId);

    int insertAliasIgnore(@Param("skillId") long skillId, @Param("aliasName") String aliasName,
                          @Param("aliasType") String aliasType, @Param("mergeSource") String mergeSource,
                          @Param("operatorId") long operatorId);

    int deleteAliases(@Param("skillId") long skillId);
}
