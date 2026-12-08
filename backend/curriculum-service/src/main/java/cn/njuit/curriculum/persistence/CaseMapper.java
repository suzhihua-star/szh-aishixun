package cn.njuit.curriculum.persistence;

import java.util.List;
import org.apache.ibatis.annotations.Param;

/**
 * 案例资源持久层（AC-19）。
 *
 * <p>实现来源：T038。
 */
public interface CaseMapper {

    CaseRow findByCode(@Param("resourceCode") String resourceCode);

    CaseRow findById(@Param("id") Long id);

    int insert(CaseRow row);

    int updateVersion(@Param("id") Long id, @Param("storagePath") String storagePath,
            @Param("fileHash") String fileHash, @Param("fileSize") Long fileSize,
            @Param("mimeType") String mimeType);

    int insertKpIgnore(@Param("resourceId") Long resourceId, @Param("kpId") Long kpId);

    List<Long> findKpIds(@Param("resourceId") Long resourceId);

    List<CaseRow> findByKp(@Param("kpId") Long kpId);

    List<CaseRow> findByCourse(@Param("courseId") Long courseId);

    /** 无筛选条件时的浏览列表（案例资源页首屏）。 */
    List<CaseRow> findAll(@Param("limit") int limit);
}
