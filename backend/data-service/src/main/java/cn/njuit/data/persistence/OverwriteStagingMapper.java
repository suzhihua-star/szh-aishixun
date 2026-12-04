package cn.njuit.data.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 覆盖导入暂存的读写，事务由应用服务层控制。 */
@Mapper
public interface OverwriteStagingMapper {

    int insert(OverwriteStagingRecord record);

    List<OverwriteStagingRecord> findPendingByBatch(@Param("batchId") long batchId);

    int markApplied(@Param("id") long id);

    int markRejectedByBatch(@Param("batchId") long batchId);
}
