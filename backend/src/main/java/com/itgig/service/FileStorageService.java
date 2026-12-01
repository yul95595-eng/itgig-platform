package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.config.AppProperties;
import com.itgig.dto.FileDtos;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.UUID;

/**
 * SPEC §6.9 文件上传（本地磁盘存储，交付物 / 头像 / 聊天附件共用）。
 * 关键业务规则（中文注释说明）：
 * 1) 存储文件名一律服务端生成（UUID + 白名单后缀），杜绝原始文件名带来的
 *    路径穿越 / 覆盖攻击；
 * 2) 超过大小上限 → 6001 FILE_TOO_LARGE（控制器层 multipart 上限由 Spring 抛
 *    MaxUploadSizeExceededException，全局异常处理器同样映射为 6001）；
 * 3) 返回的 url 为 /api/uploads/** 相对路径，WebConfig 已把该前缀映射到 app.upload.dir。
 */
@Service
public class FileStorageService {

    /** 单文件上限 20MB（毕设场景够用，SPEC §6.9） */
    private static final long MAX_SIZE = 20L * 1024 * 1024;

    /** 允许的后缀白名单：交付物压缩包、文档、图片、代码类 */
    private static final java.util.Set<String> ALLOWED_EXT = java.util.Set.of(
            "zip", "rar", "7z", "tar", "gz", "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "txt", "md", "png", "jpg", "jpeg", "gif", "webp", "svg", "java", "py", "js", "ts",
            "html", "css", "sql", "json", "xml", "yml", "yaml", "log");

    private final AppProperties appProperties;

    public FileStorageService(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    public FileDtos.FileView store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE, "文件超过 20MB 上限");
        }
        String original = file.getOriginalFilename() == null ? "unnamed" : file.getOriginalFilename();
        String ext = extensionOf(original);
        if (ext == null || !ALLOWED_EXT.contains(ext)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的文件类型: " + original);
        }
        String storedName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        try {
            Path base = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize();
            Files.createDirectories(base);
            Path target = base.resolve(storedName).normalize();
            if (!target.startsWith(base)) { // 双重保险：防解析后的路径穿越
                throw new BusinessException(ErrorCode.BAD_REQUEST, "非法存储路径");
            }
            file.transferTo(target.toFile());
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "文件写入失败: " + e.getMessage());
        }
        return new FileDtos.FileView("/api/uploads/" + storedName, original, file.getSize());
    }

    private static String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return null;
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
