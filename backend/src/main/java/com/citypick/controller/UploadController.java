package com.citypick.controller;

import com.citypick.aop.RateLimit;
import com.citypick.common.ApiResponse;
import com.citypick.security.SecurityUtils;
import com.citypick.service.UploadService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/uploads")
public class UploadController {

    private final UploadService uploadService;

    public UploadController(UploadService uploadService) {
        this.uploadService = uploadService;
    }

    @PostMapping("/images")
    @RateLimit(key = "upload:image", windowSeconds = 60, maxRequests = 30)
    public ApiResponse<Map<String, String>> uploadImage(@RequestParam("file") MultipartFile file) {
        SecurityUtils.requireCurrentUser();
        return ApiResponse.ok(uploadService.uploadImage(file));
    }
}
