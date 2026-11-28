package com.citypick.controller;

import com.citypick.common.ApiResponse;
import com.citypick.common.PageResponse;
import com.citypick.domain.vo.FollowResultVO;
import com.citypick.domain.vo.NoteCardVO;
import com.citypick.domain.vo.UserProfileVO;
import com.citypick.domain.vo.UserSummaryVO;
import com.citypick.security.LoginUser;
import com.citypick.security.SecurityUtils;
import com.citypick.service.FollowService;
import com.citypick.service.NoteService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final FollowService followService;
    private final NoteService noteService;

    public UserController(FollowService followService, NoteService noteService) {
        this.followService = followService;
        this.noteService = noteService;
    }

    @GetMapping("/{id}")
    public ApiResponse<UserProfileVO> getProfile(@PathVariable Long id) {
        Long viewerId = SecurityUtils.getCurrentUserId();
        return ApiResponse.ok(followService.getUserProfile(id, viewerId));
    }

    @GetMapping("/{id}/notes")
    public ApiResponse<PageResponse<NoteCardVO>> getUserNotes(
            @PathVariable Long id,
            @RequestParam(defaultValue = "published") String tab,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "12") int size) {
        Long viewerId = SecurityUtils.getCurrentUserId();
        return ApiResponse.ok(noteService.getUserNotes(id, tab, viewerId, page, size));
    }

    @PostMapping("/{id}/follow")
    public ApiResponse<FollowResultVO> follow(@PathVariable Long id) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(followService.follow(user.getId(), id));
    }

    @DeleteMapping("/{id}/follow")
    public ApiResponse<FollowResultVO> unfollow(@PathVariable Long id) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(followService.unfollow(user.getId(), id));
    }

    @GetMapping("/{id}/following")
    public ApiResponse<PageResponse<UserSummaryVO>> getFollowing(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long viewerId = SecurityUtils.getCurrentUserId();
        return ApiResponse.ok(followService.getFollowingList(id, viewerId, page, size));
    }

    @GetMapping("/{id}/followers")
    public ApiResponse<PageResponse<UserSummaryVO>> getFollowers(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long viewerId = SecurityUtils.getCurrentUserId();
        return ApiResponse.ok(followService.getFollowersList(id, viewerId, page, size));
    }

    @GetMapping("/{id}/mutual-following")
    public ApiResponse<PageResponse<UserSummaryVO>> getMutualFollowing(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(followService.getMutualFollowingList(id, user.getId(), page, size));
    }
}
