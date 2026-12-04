package cn.njuit.common.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一健康检查（T065）：不依赖数据库，供容器与巡检脚本快速探测进程存活。
 *
 * <p>业务级依赖检查由各服务 actuator 与巡检任务承担，这里只回答「进程在不在」。</p>
 */
@RestController
public class HealthController {

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("status", "UP");
        body.put("time", OffsetDateTime.now().toString());
        body.put("service", "industry");
        return body;
    }
}
