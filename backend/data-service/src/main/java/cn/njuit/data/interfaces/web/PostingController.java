package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.data.application.masterdata.PostingQueryService;
import cn.njuit.data.application.masterdata.PostingSummary;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 主数据浏览接口：先列表再进单条溯源（AC-05）。
 */
@RestController
@RequestMapping("/api/v1/postings")
public class PostingController {

    private final PostingQueryService postingQueryService;

    public PostingController(PostingQueryService postingQueryService) {
        this.postingQueryService = postingQueryService;
    }

    @GetMapping("/overview")
    public ApiResponse<java.util.Map<String, Object>> overview() {
        return ApiResponse.ok(postingQueryService.overview());
    }

    @GetMapping
    public ApiResponse<List<PostingSummary>> list(
            @RequestParam(required = false, defaultValue = "") String keyword,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(postingQueryService.list(keyword, limit));
    }
}
