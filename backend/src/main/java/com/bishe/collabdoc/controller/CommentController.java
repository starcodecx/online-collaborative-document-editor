package com.bishe.collabdoc.controller;

import com.bishe.collabdoc.dto.ApiResponse;
import com.bishe.collabdoc.entity.CommentRecord;
import com.bishe.collabdoc.mapper.CommentMapper;
import com.bishe.collabdoc.service.LogService;
import com.bishe.collabdoc.service.PermissionService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/documents/{documentId}/comments")
public class CommentController extends BaseController {
    private final CommentMapper commentMapper;
    private final PermissionService permissionService;
    private final LogService logService;

    public CommentController(CommentMapper commentMapper, PermissionService permissionService, LogService logService) {
        this.commentMapper = commentMapper;
        this.permissionService = permissionService;
        this.logService = logService;
    }

    @GetMapping
    public ApiResponse<?> list(@PathVariable Long documentId) {
        permissionService.requireReadable(documentId, currentUser().getId());
        List<Map<String, Object>> roots = commentMapper.listRootByDocument(documentId);
        for (Map<String, Object> root : roots) {
            Long id = Long.valueOf(String.valueOf(root.get("id")));
            root.put("replies", commentMapper.listReplies(id));
        }
        return ApiResponse.ok(roots);
    }

    @PostMapping
    public ApiResponse<?> create(@PathVariable Long documentId, @RequestBody Map<String, Object> body) {
        permissionService.requireReadable(documentId, currentUser().getId());
        CommentRecord comment = buildComment(documentId, body);
        commentMapper.insert(comment);
        logService.log(currentUser().getId(), comment.getParentId() == null ? "CREATE_COMMENT" : "REPLY_COMMENT", "DOCUMENT", documentId, comment.getContent());
        return ApiResponse.ok(comment);
    }

    @PostMapping("/{commentId}/replies")
    public ApiResponse<?> reply(@PathVariable Long documentId, @PathVariable Long commentId, @RequestBody Map<String, Object> body) {
        permissionService.requireReadable(documentId, currentUser().getId());
        Map<String, Object> payload = new LinkedHashMap<>(body);
        payload.put("parentId", commentId);
        CommentRecord reply = buildComment(documentId, payload);
        commentMapper.insert(reply);
        logService.log(currentUser().getId(), "REPLY_COMMENT", "DOCUMENT", documentId, reply.getContent());
        return ApiResponse.ok(reply);
    }

    @PostMapping("/{commentId}/resolve")
    public ApiResponse<?> resolve(@PathVariable Long documentId, @PathVariable Long commentId,
                                  @RequestParam(defaultValue = "true") boolean resolved) {
        permissionService.requireWritable(documentId, currentUser().getId());
        CommentRecord comment = commentMapper.selectById(commentId);
        comment.setResolved(resolved ? 1 : 0);
        commentMapper.updateById(comment);
        logService.log(currentUser().getId(), resolved ? "RESOLVE_COMMENT" : "REOPEN_COMMENT", "DOCUMENT", documentId, "comment=" + commentId);
        return ApiResponse.ok(comment);
    }

    private CommentRecord buildComment(Long documentId, Map<String, Object> body) {
        CommentRecord comment = new CommentRecord();
        comment.setDocumentId(documentId);
        if (body.get("parentId") != null) {
            comment.setParentId(Long.valueOf(String.valueOf(body.get("parentId"))));
        }
        comment.setUserId(currentUser().getId());
        comment.setAnchorIndex(Integer.valueOf(String.valueOf(body.getOrDefault("anchorIndex", 0))));
        comment.setAnchorLength(Integer.valueOf(String.valueOf(body.getOrDefault("anchorLength", 0))));
        comment.setSelectedText(String.valueOf(body.getOrDefault("selectedText", "")));
        comment.setContent(String.valueOf(body.getOrDefault("content", "")));
        comment.setResolved(0);
        return comment;
    }
}
