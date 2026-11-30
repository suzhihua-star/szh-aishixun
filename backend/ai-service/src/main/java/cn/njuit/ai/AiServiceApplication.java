package cn.njuit.ai;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * ai-service 启动类：抽取任务、预测、预警与模型评估。
 *
 * <p>实现来源：T029。
 */
@SpringBootApplication
@MapperScan("cn.njuit.ai.persistence")
public class AiServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiServiceApplication.class, args);
    }
}
