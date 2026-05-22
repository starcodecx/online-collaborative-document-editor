package com.bishe.collabdoc.controller;

import com.bishe.collabdoc.dto.ApiResponse;
import com.bishe.collabdoc.entity.Document;
import com.bishe.collabdoc.entity.ShareLink;
import com.bishe.collabdoc.entity.User;
import com.bishe.collabdoc.mapper.DocumentMapper;
import com.bishe.collabdoc.mapper.ShareLinkMapper;
import com.bishe.collabdoc.mapper.UserMapper;
import com.bishe.collabdoc.service.LogService;
import com.bishe.collabdoc.service.PermissionService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class ShareController extends BaseController {
    private final DocumentMapper documentMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final UserMapper userMapper;
    private final PermissionService permissionService;
    private final LogService logService;
    private final RestTemplate restTemplate = new RestTemplate();
    private final String collabUrl;

    public ShareController(DocumentMapper documentMapper,
                           ShareLinkMapper shareLinkMapper,
                           UserMapper userMapper,
                           PermissionService permissionService,
                           LogService logService,
                           @Value("${app.collab-url}") String collabUrl) {
        this.documentMapper = documentMapper;
        this.shareLinkMapper = shareLinkMapper;
        this.userMapper = userMapper;
        this.permissionService = permissionService;
        this.logService = logService;
        this.collabUrl = collabUrl;
    }

    @GetMapping("/documents/{id}/share")
    public ApiResponse<?> currentShare(@PathVariable Long id) {
        permissionService.requireOwner(id, currentUser().getId());
        ShareLink link = shareLinkMapper.findActiveByDocument(id);
        return ApiResponse.ok(link == null ? null : ownerShareDto(link));
    }

    @PostMapping("/documents/{id}/share")
    public ApiResponse<?> createOrUpdateShare(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        permissionService.requireOwner(id, currentUser().getId());
        ShareLink link = shareLinkMapper.findActiveByDocument(id);
        if (link == null) {
            link = new ShareLink();
            link.setDocumentId(id);
            link.setToken(UUID.randomUUID().toString().replace("-", ""));
            link.setEnabled(1);
        }
        link.setPassword(normalizePassword(body.get("password")));
        if (link.getId() == null) {
            shareLinkMapper.insert(link);
        } else {
            shareLinkMapper.updateById(link);
        }
        logService.log(currentUser().getId(), "UPDATE_SHARE_LINK", "DOCUMENT", id, hasPassword(link) ? "password=on" : "password=off");
        return ApiResponse.ok(ownerShareDto(link));
    }

    @DeleteMapping("/documents/{id}/share")
    public ApiResponse<?> disableShare(@PathVariable Long id) {
        permissionService.requireOwner(id, currentUser().getId());
        shareLinkMapper.disableByDocument(id);
        logService.log(currentUser().getId(), "DISABLE_SHARE_LINK", "DOCUMENT", id, "disable share link");
        return ApiResponse.ok(true);
    }

    @GetMapping("/share/{token}")
    public ApiResponse<?> shareInfo(@PathVariable String token) {
        ShareLink link = requireShareLink(token);
        Document doc = requireShareDocument(link);
        return ApiResponse.ok(publicShareInfo(link, doc));
    }

    @PostMapping("/share/{token}/verify")
    public ApiResponse<?> verifyShare(@PathVariable String token, @RequestBody(required = false) Map<String, Object> body) {
        ShareLink link = requireShareLink(token);
        Document doc = requireShareDocument(link);
        if (hasPassword(link)) {
            String password = body == null ? "" : String.valueOf(body.getOrDefault("password", ""));
            if (!link.getPassword().equals(password)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "分享密码不正确");
            }
        }
        Map<String, Object> result = publicShareInfo(link, doc);
        result.put("content", snapshot(doc.getCollabDocId()));
        return ApiResponse.ok(result);
    }

    private ShareLink requireShareLink(String token) {
        ShareLink link = shareLinkMapper.findActiveByToken(token);
        if (link == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "分享链接不存在或已关闭");
        }
        return link;
    }

    private Document requireShareDocument(ShareLink link) {
        Document doc = documentMapper.selectById(link.getDocumentId());
        if (doc == null || doc.getDeleted() == 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "分享文档不存在");
        }
        return doc;
    }

    private Map<String, Object> ownerShareDto(ShareLink link) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", link.getId());
        map.put("token", link.getToken());
        map.put("documentId", link.getDocumentId());
        map.put("enabled", link.getEnabled());
        map.put("hasPassword", hasPassword(link));
        map.put("createdAt", link.getCreatedAt());
        map.put("urlPath", "/share/" + link.getToken());
        return map;
    }

    private Map<String, Object> publicShareInfo(ShareLink link, Document doc) {
        User owner = userMapper.selectById(doc.getOwnerId());
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("token", link.getToken());
        map.put("documentId", doc.getId());
        map.put("title", doc.getTitle());
        map.put("summary", doc.getSummary() == null ? "" : doc.getSummary());
        map.put("ownerName", owner == null ? "" : owner.getNickname());
        map.put("requirePassword", hasPassword(link));
        map.put("readonly", true);
        return map;
    }

    @SuppressWarnings("unchecked")
    private Object snapshot(String collabDocId) {
        try {
            Map<String, Object> response = restTemplate.getForObject(collabUrl + "/api/docs/" + collabDocId + "/snapshot", Map.class);
            if (response != null && response.get("data") != null) {
                return response.get("data");
            }
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "协同服务不可用，暂时无法读取分享内容");
        }
        return Map.of("ops", List.of(Map.of("insert", "\n")));
    }

    private String normalizePassword(Object raw) {
        if (raw == null) return null;
        String value = String.valueOf(raw).trim();
        return value.isEmpty() ? null : value;
    }

    private boolean hasPassword(ShareLink link) {
        return link.getPassword() != null && !link.getPassword().isBlank();
    }
}
