package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import cn.njuit.data.application.trace.PostingTraceService;
import cn.njuit.data.interfaces.web.dto.TraceResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 单条招聘记录溯源查询（AC-05）。
 *
 * <p>实现来源：T025。
 */
@RestController
@RequestMapping("/api/v1/postings")
public class TraceController {

    private final PostingTraceService traceService;

    public TraceController(PostingTraceService traceService) {
        this.traceService = traceService;
    }

    @GetMapping("/{id}/trace")
    public ApiResponse<TraceResponse> trace(@PathVariable("id") long id) {
        try {
            return ApiResponse.ok(TraceResponse.of(traceService.trace(id)));
        } catch (IllegalArgumentException ex) {
            return ApiResponse.error(ErrorCode.NOT_FOUND, ex.getMessage());
        }
    }
}
