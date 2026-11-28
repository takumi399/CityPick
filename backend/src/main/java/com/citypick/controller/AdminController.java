package com.citypick.controller;

import com.citypick.common.ApiResponse;
import com.citypick.common.PageResponse;
import com.citypick.domain.dto.ChannelSaveRequest;
import com.citypick.domain.dto.TakedownRequest;
import com.citypick.domain.dto.UserStatusRequest;
import com.citypick.domain.vo.AdminOverviewVO;
import com.citypick.domain.vo.AuditLogVO;
import com.citypick.domain.vo.ChannelVO;
import com.citypick.domain.vo.NoteCardVO;
import com.citypick.domain.vo.UserSummaryVO;
import com.citypick.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/overview")
    public ApiResponse<AdminOverviewVO> getOverview() {
        return ApiResponse.ok(adminService.getOverview());
    }

    @GetMapping("/notes")
    public ApiResponse<PageResponse<NoteCardVO>> listNotes(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long channelId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "15") int size) {
        return ApiResponse.ok(adminService.listNotes(status, channelId, keyword, page, size));
    }

    @PostMapping("/notes/{id}/takedown")
    public ApiResponse<NoteCardVO> takedownNote(
            @PathVariable Long id,
            @Valid @RequestBody TakedownRequest req) {
        return ApiResponse.ok(adminService.takedownNote(id, req.getReason()));
    }

    @PostMapping("/notes/{id}/restore")
    public ApiResponse<NoteCardVO> restoreNote(@PathVariable Long id) {
        return ApiResponse.ok(adminService.restoreNote(id));
    }

    @GetMapping("/channels")
    public ApiResponse<List<ChannelVO>> listChannels() {
        return ApiResponse.ok(adminService.listAllChannels());
    }

    @PostMapping("/channels")
    public ApiResponse<ChannelVO> createChannel(@Valid @RequestBody ChannelSaveRequest req) {
        return ApiResponse.ok(adminService.createChannel(req));
    }

    @PutMapping("/channels/{id}")
    public ApiResponse<ChannelVO> updateChannel(
            @PathVariable Long id,
            @Valid @RequestBody ChannelSaveRequest req) {
        return ApiResponse.ok(adminService.updateChannel(id, req));
    }

    @GetMapping("/users")
    public ApiResponse<PageResponse<UserSummaryVO>> listUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "15") int size) {
        return ApiResponse.ok(adminService.listUsers(keyword, page, size));
    }

    @PutMapping("/users/{id}/status")
    public ApiResponse<UserSummaryVO> updateUserStatus(
            @PathVariable Long id,
            @Valid @RequestBody UserStatusRequest req) {
        return ApiResponse.ok(adminService.updateUserStatus(id, req));
    }

    @GetMapping("/audit-logs")
    public ApiResponse<PageResponse<AuditLogVO>> listAuditLogs(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(adminService.listAuditLogs(page, size));
    }
}
