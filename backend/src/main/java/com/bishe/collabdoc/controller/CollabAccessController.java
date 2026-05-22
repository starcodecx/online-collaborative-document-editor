package com.bishe.collabdoc.controller;

import com.bishe.collabdoc.dto.ApiResponse;
import com.bishe.collabdoc.entity.Document;
import com.bishe.collabdoc.mapper.DocumentMapper;
import com.bishe.collabdoc.security.JwtService;
import com.bishe.collabdoc.service.PermissionService;
import io.jsonwebtoken.Claims;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/collab")
public class CollabAccessController {
    private final JwtService jwtService;
    private final DocumentMapper documentMapper;
    private final PermissionService permissionService;

    public CollabAccessController(JwtService jwtService, DocumentMapper documentMapper, PermissionService permissionService) {
        this.jwtService = jwtService;
        this.documentMapper = documentMapper;
        this.permissionService = permissionService;
    }

    @PostMapping("/authorize")
    public ApiResponse<?> authorize(@RequestBody Map<String, String> body) {
        Claims claims = jwtService.parse(body.get("token"));
        Long userId = Long.valueOf(String.valueOf(claims.get("uid")));
        Document doc = documentMapper.findByCollabDocId(body.get("collabDocId"));
        if (doc == null) {
            return ApiResponse.fail("文档不存在");
        }
        String role = permissionService.roleOf(doc, userId);
        boolean canRead = !"NONE".equals(role);
        boolean canWrite = "OWNER".equals(role) || "EDITOR".equals(role);
        return ApiResponse.ok(Map.of(
                "userId", userId,
                "username", claims.getSubject(),
                "nickname", String.valueOf(claims.get("nickname")),
                "documentId", doc.getId(),
                "role", role,
                "canRead", canRead,
                "canWrite", canWrite
        ));
    }
}
