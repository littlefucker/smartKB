package com.smartkb.controller;

import com.smartkb.service.DocumentService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/*
 * ═══ DocumentController —— 上传端点（文件上传的门牌）═══
 *
 * POST /api/doc/upload   multipart/form-data，字段名 file
 *
 * 对照 Day30 学过的 @RequestBody（收 JSON）：
 *   文件上传不是 JSON，是 multipart 格式——注解换 @RequestParam MultipartFile，
 *   Spring 自动把文件部分装进 MultipartFile 对象（getBytes/getOriginalFilename）。
 *
 * 测试（PowerShell，$t 是登录拿到的令牌）：
 *   curl.exe -s -H "Authorization: Bearer $t" -F "file=@D:/你的文件.txt" http://localhost:8090/api/doc/upload
 *   （-H 是加请求头；-F 是 multipart 表单提交；@ 表示读本地文件）
 */
@RestController
@RequestMapping("/api/doc")
public class DocumentController {

    private final DocumentService documentService;

    // 构造器注入（Day29 的正规姿势，比 @Autowired 字段注入更利于测试）
    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping("/upload")
    public String upload(@RequestParam("file") MultipartFile file, Authentication auth) throws IOException {
        // auth：Spring 看到 Authentication 这个类型，就把"当前登录的人"传进来（JwtAuthFilter 里登记的那个）
        return documentService.ingest(file, auth.getName());      // getName() 就是令牌里的用户名
    }
}
