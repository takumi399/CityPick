package com.citypick.controller;

import com.citypick.aop.PreventResubmit;
import com.citypick.aop.RateLimit;
import com.citypick.common.ApiResponse;
import com.citypick.common.ClientIpUtils;
import com.citypick.common.CursorPageResponse;
import com.citypick.domain.dto.NoteSaveRequest;
import com.citypick.domain.vo.NoteCardVO;
import com.citypick.domain.vo.NoteDetailVO;
import com.citypick.security.LoginUser;
import com.citypick.security.SecurityUtils;
import com.citypick.service.NoteService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/notes")
public class NoteController {

    private final NoteService noteService;

    public NoteController(NoteService noteService) {
        this.noteService = noteService;
    }

    @GetMapping("/discover")
    public ApiResponse<CursorPageResponse<NoteCardVO>> discover(
            @RequestParam(required = false) Long channelId,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "12") int limit) {
        Long viewerId = SecurityUtils.getCurrentUserId();
        return ApiResponse.ok(noteService.discover(channelId, tag, keyword, cursor, limit, viewerId));
    }

    @GetMapping("/following")
    public ApiResponse<CursorPageResponse<NoteCardVO>> following(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "12") int limit) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(noteService.followingFeed(user.getId(), cursor, limit));
    }

    @GetMapping("/hot")
    public ApiResponse<Map<String, Object>> hot(@RequestParam(defaultValue = "20") int limit) {
        Long viewerId = SecurityUtils.getCurrentUserId();
        return ApiResponse.ok(noteService.hotRanking(limit, viewerId));
    }

    @GetMapping("/{id}")
    public ApiResponse<NoteDetailVO> detail(
            @PathVariable Long id,
            @RequestHeader(value = "X-Benchmark-Bypass-Cache", required = false) String bypassCacheHeader,
            HttpServletRequest request) {
        LoginUser currentUser = SecurityUtils.getCurrentUser();
        Long viewerId = currentUser != null ? currentUser.getId() : null;
        boolean isAdmin = currentUser != null && currentUser.isAdmin();
        String viewerKey = viewerId != null
                ? "u:" + viewerId
                : "ip:" + ClientIpUtils.resolveClientIp(request);
        boolean bypass = "true".equalsIgnoreCase(bypassCacheHeader);
        return ApiResponse.ok(noteService.getNoteDetail(id, viewerId, isAdmin, viewerKey, bypass));
    }

    @PostMapping
    @RateLimit(key = "note:create", windowSeconds = 60, maxRequests = 20)
    @PreventResubmit(ttlSeconds = 2)
    public ApiResponse<NoteDetailVO> create(@Valid @RequestBody NoteSaveRequest req) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(noteService.createNote(user.getId(), req));
    }

    @PutMapping("/{id}")
    @RateLimit(key = "note:update", windowSeconds = 60, maxRequests = 30)
    public ApiResponse<NoteDetailVO> update(@PathVariable Long id, @Valid @RequestBody NoteSaveRequest req) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(noteService.updateNote(id, user.getId(), req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        LoginUser user = SecurityUtils.requireCurrentUser();
        noteService.deleteNote(id, user.getId(), user.isAdmin());
        return ApiResponse.ok();
    }
}
