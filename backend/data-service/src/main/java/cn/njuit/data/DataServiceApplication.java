package cn.njuit.data;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * data-service 启动类：数据域（来源、批次、主数据、技能、统计、建议、区域字典）。
 *
 * <p>实现来源：T023。
 */
@SpringBootApplication
@MapperScan("cn.njuit.data.persistence")
public class DataServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DataServiceApplication.class, args);
    }
}
