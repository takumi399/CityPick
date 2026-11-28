package com.citypick.controller;

import com.citypick.aop.PreventResubmit;
import com.citypick.aop.RateLimit;
import com.citypick.common.ApiResponse;
import com.citypick.common.PageResponse;
import com.citypick.domain.dto.CommentCreateRequest;
import com.citypick.domain.vo.CommentVO;
import com.citypick.domain.vo.InteractionResultVO;
import com.citypick.security.LoginUser;
import com.citypick.security.SecurityUtils;
import com.citypick.service.InteractionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class InteractionController {

    private final InteractionService interactionService;

    public InteractionController(InteractionService interactionService) {
        this.interactionService = interactionService;
    }

    @PostMapping("/notes/{id}/like")
    @RateLimit(key = "note:like", windowSeconds = 60, maxRequests = 30)
    public ApiResponse<InteractionResultVO> like(@PathVariable Long id) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(interactionService.likeNote(id, user.getId()));
    }

    @DeleteMapping("/notes/{id}/like")
    @RateLimit(key = "note:like", windowSeconds = 60, maxRequests = 30)
    public ApiResponse<InteractionResultVO> unlike(@PathVariable Long id) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(interactionService.unlikeNote(id, user.getId()));
    }

    @PostMapping("/notes/{id}/bookmark")
    @RateLimit(key = "note:bookmark", windowSeconds = 60, maxRequests = 30)
    public ApiResponse<InteractionResultVO> bookmark(@PathVariable Long id) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(interactionService.bookmarkNote(id, user.getId()));
    }

    @DeleteMapping("/notes/{id}/bookmark")
    @RateLimit(key = "note:bookmark", windowSeconds = 60, maxRequests = 30)
    public ApiResponse<InteractionResultVO> unbookmark(@PathVariable Long id) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(interactionService.unbookmarkNote(id, user.getId()));
    }

    @GetMapping("/notes/{id}/comments")
    public ApiResponse<PageResponse<CommentVO>> getComments(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        LoginUser currentUser = SecurityUtils.getCurrentUser();
        Long viewerId = currentUser != null ? currentUser.getId() : null;
        boolean isAdmin = currentUser != null && currentUser.isAdmin();
        return ApiResponse.ok(interactionService.getComments(id, viewerId, isAdmin, page, size));
    }

    @PostMapping("/notes/{id}/comments")
    @RateLimit(key = "note:comment", windowSeconds = 60, maxRequests = 15)
    @PreventResubmit(ttlSeconds = 2)
    public ApiResponse<CommentVO> createComment(
            @PathVariable Long id,
            @Valid @RequestBody CommentCreateRequest req) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(interactionService.createComment(id, user.getId(), req));
    }

    @DeleteMapping("/comments/{commentId}")
    public ApiResponse<Void> deleteComment(@PathVariable Long commentId) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        interactionService.deleteComment(commentId, user.getId(), user.isAdmin());
        return ApiResponse.ok();
    }
}
