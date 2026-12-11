package cn.njuit.ai.config;

import org.mybatis.spring.boot.autoconfigure.ConfigurationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 把 data-service 的 schema 名注入 MyBatis 变量，供跨 schema 查询使用。
 *
 * <p>ai-service 的预测历史在 data_db，而本地表在 ai_db；测试把两套迁移放在同一 schema 时
 * 通过 app.db.data-schema 指向测试库名，生产默认 data_db。
 */
@Configuration
public class MybatisSchemaConfig {

    @Bean
    public ConfigurationCustomizer dataSchemaVariable(
            @Value("${app.db.data-schema:data_db}") String dataSchema) {
        final String schema = dataSchema == null ? "" : dataSchema.trim();
        return configuration -> configuration.getVariables().put("dataSchema", schema);
    }
}
