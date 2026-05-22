package com.bishe.collabdoc.service;

import com.bishe.collabdoc.entity.Document;
import com.bishe.collabdoc.entity.Permission;
import com.bishe.collabdoc.mapper.DocumentMapper;
import com.bishe.collabdoc.mapper.PermissionMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PermissionService {
    private final DocumentMapper documentMapper;
    private final PermissionMapper permissionMapper;

    public PermissionService(DocumentMapper documentMapper, PermissionMapper permissionMapper) {
        this.documentMapper = documentMapper;
        this.permissionMapper = permissionMapper;
    }

    public Document requireReadable(Long documentId, Long userId) {
        Document doc = documentMapper.selectById(documentId);
        if (doc == null || doc.getDeleted() == 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "文档不存在");
        }
        if (canRead(doc, userId)) {
            return doc;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "无文档访问权限");
    }

    public Document requireWritable(Long documentId, Long userId) {
        Document doc = requireReadable(documentId, userId);
        if (canWrite(doc, userId)) {
            return doc;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "当前角色不可编辑");
    }

    public Document requireOwner(Long documentId, Long userId) {
        Document doc = requireReadable(documentId, userId);
        if (doc.getOwnerId().equals(userId)) {
            return doc;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "仅所有者可操作");
    }

    public String roleOf(Document doc, Long userId) {
        if (doc.getOwnerId().equals(userId)) {
            return "OWNER";
        }
        Permission permission = permissionMapper.findByDocAndUser(doc.getId(), userId);
        if (permission != null) {
            return permission.getRole();
        }
        return "PUBLIC".equals(doc.getVisibility()) ? "VIEWER" : "NONE";
    }

    public boolean canRead(Document doc, Long userId) {
        return !"NONE".equals(roleOf(doc, userId));
    }

    public boolean canWrite(Document doc, Long userId) {
        String role = roleOf(doc, userId);
        return "OWNER".equals(role) || "EDITOR".equals(role);
    }
}
