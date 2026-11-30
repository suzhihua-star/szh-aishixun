package cn.njuit.data.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * data_source 访问。
 *
 * <p>实现来源：T023。
 */
@Mapper
public interface DataSourceMapper {

    SourceRecord findByCode(@Param("code") String code);

    SourceRecord findById(@Param("id") long id);

    List<SourceRecord> findAll();

    int insert(SourceRecord record);

    int authorize(@Param("id") long id,
                  @Param("doc") String doc,
                  @Param("validFrom") LocalDate validFrom,
                  @Param("authorizedBy") Long authorizedBy);
}
