package cn.njuit.system;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * system-service 启动类（用户、角色、权限、审计、复核）。
 *
 * <p>实现来源：T042。
 */
@SpringBootApplication(scanBasePackages = "cn.njuit")
public class SystemServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(SystemServiceApplication.class, args);
    }
}
