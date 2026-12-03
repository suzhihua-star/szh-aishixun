package cn.njuit.data.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * import_batch 访问：批次创建与结果回写。事务由应用服务层控制。
 *
 * <p>实现来源：T023。
 */
@Mapper
public interface ImportBatchMapper {

    int insert(ImportBatchRecord record);

    ImportBatchRecord findById(@Param("id") long id);

    ImportBatchRecord findBySourceAndHash(@Param("sourceId") long sourceId,
                                         @Param("fileHash") String fileHash);

    java.util.List<ImportBatchRecord> findAll(@Param("limit") int limit);

    int updateResult(@Param("id") long id,
                     @Param("status") String status,
                     @Param("successRows") int successRows,
                     @Param("failedRows") int failedRows,
                     @Param("rejectReason") String rejectReason);
}
