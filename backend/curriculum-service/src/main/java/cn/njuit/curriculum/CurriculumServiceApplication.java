package cn.njuit.curriculum;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * curriculum-service 启动类：课程、知识点与案例资源。
 *
 * <p>实现来源：T036。
 */
@SpringBootApplication
@MapperScan("cn.njuit.curriculum.persistence")
public class CurriculumServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CurriculumServiceApplication.class, args);
    }
}
