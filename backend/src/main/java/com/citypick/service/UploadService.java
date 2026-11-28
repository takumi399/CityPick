package com.citypick.service;

import com.citypick.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.UUID;

@Service
public class UploadService {
    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;

    private final Path uploadRoot;

    public UploadService(@Value("${citypick.upload.dir:../.runtime/uploads}") String uploadDir) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public Map<String, String> uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("请选择要上传的图片");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw BusinessException.badRequest("图片大小不能超过 5MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw BusinessException.badRequest("读取上传文件失败");
        }

        if (bytes.length > MAX_IMAGE_BYTES) {
            throw BusinessException.badRequest("图片大小不能超过 5MB");
        }

        String ext = detectImageExtension(bytes);
        if (ext == null) {
            throw BusinessException.badRequest("仅支持 JPEG、PNG 或 WEBP 格式图片");
        }

        String filename = UUID.randomUUID().toString().replace("-", "") + ext;
        try {
            Files.createDirectories(uploadRoot);
            Path target = uploadRoot.resolve(filename).normalize();
            if (!target.startsWith(uploadRoot)) {
                throw BusinessException.badRequest("非法文件路径");
            }
            Files.write(target, bytes);
        } catch (IOException ex) {
            throw new RuntimeException("保存图片文件失败", ex);
        }

        return Map.of("url", "/uploads/" + filename);
    }

    private String detectImageExtension(byte[] bytes) {
        if (bytes.length < 12) {
            return null;
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return ".png";
        }
        // WEBP: RIFF....WEBP
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return ".webp";
        }
        return null;
    }
}
