package com.itgig.web;

import com.itgig.common.ApiResponse;
import com.itgig.dto.FileDtos.FileView;
import com.itgig.service.FileStorageService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * SPEC §6.9 文件上传：multipart 字段名 file → {url,name,size}。
 * 说明：multipart 表单字段是文件载体而非业务数据，不违反
 * “写接口禁止 @RequestParam 承载业务数据”的约束（§6.7 注）。
 * 大小限制由 spring.servlet.multipart 配置控制，超限 → 6001。
 */
@RestController
@RequestMapping("/api")
public class FileController {

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @PostMapping("/files")
    public ApiResponse<FileView> upload(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(fileStorageService.store(file));
    }
}
