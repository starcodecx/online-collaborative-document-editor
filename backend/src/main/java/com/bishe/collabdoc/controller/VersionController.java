package com.bishe.collabdoc.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.bishe.collabdoc.dto.ApiResponse;
import com.bishe.collabdoc.entity.Document;
import com.bishe.collabdoc.entity.VersionRecord;
import com.bishe.collabdoc.mapper.DocumentMapper;
import com.bishe.collabdoc.mapper.VersionMapper;
import com.bishe.collabdoc.service.LogService;
import com.bishe.collabdoc.service.PermissionService;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/documents/{documentId}/versions")
public class VersionController extends BaseController {
    private final VersionMapper versionMapper;
    private final DocumentMapper documentMapper;
    private final PermissionService permissionService;
    private final LogService logService;

    public VersionController(VersionMapper versionMapper, DocumentMapper documentMapper, PermissionService permissionService, LogService logService) {
        this.versionMapper = versionMapper;
        this.documentMapper = documentMapper;
        this.permissionService = permissionService;
        this.logService = logService;
    }

    @GetMapping
    public ApiResponse<?> list(@PathVariable Long documentId) {
        permissionService.requireReadable(documentId, currentUser().getId());
        return ApiResponse.ok(versionMapper.selectList(new QueryWrapper<VersionRecord>()
                .eq("document_id", documentId)
                .orderByDesc("version_no")));
    }

    @PostMapping
    public ApiResponse<?> create(@PathVariable Long documentId, @RequestBody Map<String, Object> body) {
        Document doc = permissionService.requireWritable(documentId, currentUser().getId());
        VersionRecord version = new VersionRecord();
        version.setDocumentId(documentId);
        version.setVersionNo(versionMapper.maxVersionNo(documentId) + 1);
        version.setTitle(String.valueOf(body.getOrDefault("title", doc.getTitle())));
        version.setContentJson(String.valueOf(body.getOrDefault("contentJson", "{\"ops\":[]}")));
        version.setCreatedBy(currentUser().getId());
        versionMapper.insert(version);
        logService.log(currentUser().getId(), "CREATE_VERSION", "DOCUMENT", documentId, "v" + version.getVersionNo());
        return ApiResponse.ok(version);
    }

    @PostMapping("/{versionId}/rollback")
    public ApiResponse<?> rollback(@PathVariable Long documentId, @PathVariable Long versionId) {
        permissionService.requireWritable(documentId, currentUser().getId());
        VersionRecord version = versionMapper.selectById(versionId);
        if (version == null || !version.getDocumentId().equals(documentId)) {
            return ApiResponse.fail("版本不存在");
        }
        Document doc = documentMapper.selectById(documentId);
        doc.setTitle(version.getTitle());
        documentMapper.updateById(doc);
        logService.log(currentUser().getId(), "ROLLBACK_VERSION", "DOCUMENT", documentId, "v" + version.getVersionNo());
        return ApiResponse.ok(version);
    }
}
