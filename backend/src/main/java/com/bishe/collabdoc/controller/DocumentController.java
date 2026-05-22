package com.bishe.collabdoc.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.bishe.collabdoc.dto.ApiResponse;
import com.bishe.collabdoc.entity.Document;
import com.bishe.collabdoc.entity.Permission;
import com.bishe.collabdoc.entity.User;
import com.bishe.collabdoc.mapper.DocumentMapper;
import com.bishe.collabdoc.mapper.PermissionMapper;
import com.bishe.collabdoc.mapper.UserMapper;
import com.bishe.collabdoc.service.LogService;
import com.bishe.collabdoc.service.PermissionService;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/documents")
public class DocumentController extends BaseController {
    private final DocumentMapper documentMapper;
    private final PermissionMapper permissionMapper;
    private final UserMapper userMapper;
    private final PermissionService permissionService;
    private final LogService logService;
    private final RestTemplate restTemplate = new RestTemplate();
    private final String collabUrl;

    public DocumentController(DocumentMapper documentMapper, PermissionMapper permissionMapper, UserMapper userMapper,
                              PermissionService permissionService, LogService logService,
                              @Value("${app.collab-url}") String collabUrl) {
        this.documentMapper = documentMapper;
        this.permissionMapper = permissionMapper;
        this.userMapper = userMapper;
        this.permissionService = permissionService;
        this.logService = logService;
        this.collabUrl = collabUrl;
    }

    @GetMapping
    public ApiResponse<?> list() {
        return ApiResponse.ok(documentMapper.visibleDocuments(currentUser().getId()));
    }

    @PostMapping
    public ApiResponse<?> create(@RequestBody Map<String, Object> body) {
        String title = String.valueOf(body.getOrDefault("title", "未命名文档"));
        String collabDocId = "doc-" + UUID.randomUUID();
        Document doc = new Document();
        doc.setTitle(title);
        doc.setSummary(String.valueOf(body.getOrDefault("summary", "")));
        doc.setOwnerId(currentUser().getId());
        doc.setVisibility(String.valueOf(body.getOrDefault("visibility", "PRIVATE")));
        doc.setCollabDocId(collabDocId);
        doc.setDeleted(0);
        documentMapper.insert(doc);
        initCollabDoc(collabDocId, body.getOrDefault("content", defaultDelta()));
        logService.log(currentUser().getId(), "CREATE_DOCUMENT", "DOCUMENT", doc.getId(), title);
        return ApiResponse.ok(doc);
    }

    @GetMapping("/{id}")
    public ApiResponse<?> detail(@PathVariable Long id) {
        Document doc = permissionService.requireReadable(id, currentUser().getId());
        return ApiResponse.ok(Map.of("document", doc, "role", permissionService.roleOf(doc, currentUser().getId())));
    }

    @PutMapping("/{id}")
    public ApiResponse<?> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Document doc = permissionService.requireOwner(id, currentUser().getId());
        if (body.containsKey("title")) doc.setTitle(String.valueOf(body.get("title")));
        if (body.containsKey("summary")) doc.setSummary(String.valueOf(body.get("summary")));
        if (body.containsKey("visibility")) doc.setVisibility(String.valueOf(body.get("visibility")));
        if (body.containsKey("sharePassword")) doc.setSharePassword(String.valueOf(body.get("sharePassword")));
        documentMapper.updateById(doc);
        logService.log(currentUser().getId(), "UPDATE_DOCUMENT", "DOCUMENT", id, doc.getTitle());
        return ApiResponse.ok(doc);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<?> delete(@PathVariable Long id) {
        Document doc = permissionService.requireOwner(id, currentUser().getId());
        doc.setDeleted(1);
        documentMapper.updateById(doc);
        logService.log(currentUser().getId(), "DELETE_DOCUMENT", "DOCUMENT", id, doc.getTitle());
        return ApiResponse.ok(true);
    }

    @GetMapping("/{id}/permissions")
    public ApiResponse<?> permissions(@PathVariable Long id) {
        permissionService.requireOwner(id, currentUser().getId());
        return ApiResponse.ok(permissionMapper.listByDocument(id));
    }

    @PostMapping("/{id}/permissions")
    public ApiResponse<?> grant(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Document doc = permissionService.requireOwner(id, currentUser().getId());
        User target = resolveUser(body.get("usernameOrEmail") != null ? body.get("usernameOrEmail") : body.get("userId"));
        if (target.getId().equals(doc.getOwnerId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "所有者不需要额外授权");
        }

        String role = String.valueOf(body.getOrDefault("role", "VIEWER")).toUpperCase();
        if (!"EDITOR".equals(role) && !"VIEWER".equals(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "角色只能是 EDITOR 或 VIEWER");
        }

        Permission permission = permissionMapper.findByDocAndUser(id, target.getId());
        if (permission == null) {
            permission = new Permission();
            permission.setDocumentId(id);
            permission.setUserId(target.getId());
            permission.setRole(role);
            permissionMapper.insert(permission);
        } else {
            permission.setRole(role);
            permissionMapper.updateById(permission);
        }
        logService.log(currentUser().getId(), "GRANT_PERMISSION", "DOCUMENT", id, "user=" + target.getUsername() + ", role=" + role);
        return ApiResponse.ok(Map.of(
                "id", permission.getId(),
                "userId", target.getId(),
                "username", target.getUsername(),
                "nickname", target.getNickname(),
                "email", target.getEmail() == null ? "" : target.getEmail(),
                "role", permission.getRole()
        ));
    }

    @DeleteMapping("/{id}/permissions/{permissionId}")
    public ApiResponse<?> revoke(@PathVariable Long id, @PathVariable Long permissionId) {
        permissionService.requireOwner(id, currentUser().getId());
        permissionMapper.deleteById(permissionId);
        logService.log(currentUser().getId(), "REVOKE_PERMISSION", "DOCUMENT", id, "permission=" + permissionId);
        return ApiResponse.ok(true);
    }

    @PostMapping("/import")
    public ApiResponse<?> importFile(@RequestParam("file") MultipartFile file) throws Exception {
        String name = file.getOriginalFilename() == null ? "导入文档" : file.getOriginalFilename();
        String text;
        if (name.endsWith(".docx")) {
            try (XWPFDocument word = new XWPFDocument(file.getInputStream())) {
                StringBuilder sb = new StringBuilder();
                for (XWPFParagraph paragraph : word.getParagraphs()) {
                    sb.append(paragraph.getText()).append("\n");
                }
                text = sb.toString();
            }
        } else {
            text = new String(file.getBytes(), StandardCharsets.UTF_8);
        }
        String title = name.replaceAll("\\.(txt|docx)$", "");
        return create(Map.of("title", title, "content", deltaFromText(text)));
    }

    @PostMapping("/{id}/export")
    public ResponseEntity<ByteArrayResource> export(@PathVariable Long id, @RequestBody Map<String, Object> body) throws Exception {
        Document doc = permissionService.requireReadable(id, currentUser().getId());
        String format = String.valueOf(body.getOrDefault("format", "txt"));
        String text = String.valueOf(body.getOrDefault("text", ""));
        byte[] bytes;
        String filename = doc.getTitle() + ("docx".equals(format) ? ".docx" : ".txt");
        if ("docx".equals(format)) {
            try (XWPFDocument word = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                for (String line : text.split("\\R")) {
                    word.createParagraph().createRun().setText(line);
                }
                word.write(out);
                bytes = out.toByteArray();
            }
        } else {
            bytes = text.getBytes(StandardCharsets.UTF_8);
        }
        logService.log(currentUser().getId(), "EXPORT_DOCUMENT", "DOCUMENT", id, format);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(new ByteArrayResource(bytes));
    }

    @GetMapping("/users/search")
    public ApiResponse<?> users(@RequestParam(defaultValue = "") String keyword) {
        QueryWrapper<User> wrapper = new QueryWrapper<User>()
                .select("id", "username", "nickname", "email", "role")
                .last("limit 20");
        if (!keyword.isBlank()) {
            wrapper.and(w -> w.like("username", keyword).or().like("nickname", keyword).or().like("email", keyword));
        }
        return ApiResponse.ok(userMapper.selectMaps(wrapper));
    }

    private User resolveUser(Object raw) {
        if (raw == null || String.valueOf(raw).isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入用户名、邮箱或用户ID");
        }
        String keyword = String.valueOf(raw).trim();
        User user = userMapper.findByUsernameOrEmail(keyword);
        if (user == null && keyword.matches("\\d+")) {
            user = userMapper.selectById(Long.valueOf(keyword));
        }
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "目标用户不存在");
        }
        return user;
    }

    private void initCollabDoc(String collabDocId, Object content) {
        try {
            restTemplate.postForObject(collabUrl + "/api/docs/" + collabDocId + "/init", Map.of("content", content), Map.class);
        } catch (Exception ignored) {
            // 协同服务稍后启动时，前端连接也会触发文档初始化。
        }
    }

    private Map<String, Object> defaultDelta() {
        return Map.of("ops", List.of(Map.of("insert", "\n")));
    }

    private Map<String, Object> deltaFromText(String text) {
        return Map.of("ops", List.of(Map.of("insert", text.endsWith("\n") ? text : text + "\n")));
    }
}
