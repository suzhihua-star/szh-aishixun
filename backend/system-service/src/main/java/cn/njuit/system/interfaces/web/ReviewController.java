package cn.njuit.system.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.system.application.review.ReviewService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 复核单接口（INV-10 / AC-25）：列表与裁决。
 *
 * <p>前端「待复核」页消费本接口；裁决人从网关透传的 X-User-Id 取，
 * 不信任请求体里的“复核人”字段。</p>
 */
@RestController
@RequestMapping("/api/v1/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.ok(reviewService.list(status, limit));
    }

    @PostMapping("/{id}/decide")
    public ApiResponse<Map<String, Object>> decide(
            @PathVariable long id,
            @RequestBody DecideRequest body,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @RequestHeader(value = "X-User-Name", required = false) String operatorName) {
        if (body == null || body.approve == null) {
            throw new IllegalArgumentException("approve 不能为空");
        }
        long userId = operatorId == null ? 0L : operatorId;
        String username = operatorName == null || operatorName.trim().isEmpty()
                ? "user-" + userId : operatorName;
        return ApiResponse.ok(
                reviewService.decide(id, body.approve, body.reason, userId, username));
    }

    /** 请求体：是否通过 + 结论说明。 */
    public static class DecideRequest {
        public Boolean approve;
        public String reason;
    }
}
