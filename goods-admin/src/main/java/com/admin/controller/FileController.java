package com.admin.controller;

import com.admin.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 文件上传：商品图片保存到本地 uploads 目录，返回可直接访问的相对地址
 */
@Slf4j
@RestController
@RequestMapping("/file")
public class FileController {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp", "bmp");

    @Value("${file.upload-dir}")
    private String uploadDir;

    /**
     * 上传商品图片：POST /file/upload（multipart/form-data，字段名 file）
     */
    @PostMapping("/upload")
    public Result<String> upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return Result.fail("请选择要上传的图片");
        }
        String originalName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String extension = StringUtils.getFilenameExtension(originalName);
        extension = extension == null ? "" : extension.toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            return Result.fail("仅支持 jpg、png、gif、webp、bmp 格式的图片");
        }

        String dateDir = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        Path dir = Paths.get(uploadDir, "goods", dateDir).toAbsolutePath().normalize();
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path target = dir.resolve(fileName);

        try {
            Files.createDirectories(dir);
            file.transferTo(target);
        } catch (IOException e) {
            log.error("商品图片保存失败: {}", originalName, e);
            return Result.fail("图片保存失败，请稍后重试");
        }

        String url = "/uploads/goods/" + dateDir + "/" + fileName;
        log.info("商品图片上传成功: {} -> {}", originalName, url);
        return Result.success(url);
    }
}
