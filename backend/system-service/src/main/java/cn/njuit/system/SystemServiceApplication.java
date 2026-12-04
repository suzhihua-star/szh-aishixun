package cn.njuit.system;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * system-service 启动类（用户、角色、权限、审计、复核、巡检）。
 *
 * <p>实现来源：T042 / T065。
 */
@SpringBootApplication(scanBasePackages = "cn.njuit")
@EnableScheduling
public class SystemServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(SystemServiceApplication.class, args);
    }
}
