package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.common.PageResult;
import com.itgig.domain.enums.ReviewDirection;
import com.itgig.dto.ProjectDtos.ReviewRequest;
import com.itgig.dto.ProjectDtos.ReviewView;
import com.itgig.security.CurrentUser;
import com.itgig.security.SecurityPrincipal;
import com.itgig.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * SPEC §6.6 评价端点。
 * 规则在 ReviewService：项目须 COMPLETED、本人是双方之一、方向未评过（重复 5005/409）；
 * 写入后重算对方均分并触发成长值。方向由服务根据当前身份自动判定。
 */
@RestController
@RequestMapping("/api")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    /** 提交评价（POST /api/projects/{id}/reviews） */
    @PostMapping("/projects/{id}/reviews")
    public ApiResponse<ReviewView> review(@PathVariable Long id,
                                          @Valid @RequestBody ReviewRequest req) {
        SecurityPrincipal me = CurrentUser.require();
        return ApiResponse.ok(reviewService.review(id, req, me));
    }

    /** 某用户收到的评价分页；direction 可选（CLIENT_TO_DEVELOPER / DEVELOPER_TO_CLIENT） */
    @GetMapping("/users/{id}/reviews")
    public ApiResponse<PageResult<ReviewView>> received(@PathVariable Long id,
                                                        @RequestParam(required = false) ReviewDirection direction,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(reviewService.receivedByUser(id, direction, page, size));
    }
}
