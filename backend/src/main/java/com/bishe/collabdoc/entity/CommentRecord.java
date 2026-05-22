package com.bishe.collabdoc.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("comments")
public class CommentRecord {
    private Long id;
    private Long documentId;
    private Long parentId;
    private Long userId;
    private Integer anchorIndex;
    private Integer anchorLength;
    private String selectedText;
    private String content;
    private Integer resolved;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getDocumentId() { return documentId; }
    public void setDocumentId(Long documentId) { this.documentId = documentId; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Integer getAnchorIndex() { return anchorIndex; }
    public void setAnchorIndex(Integer anchorIndex) { this.anchorIndex = anchorIndex; }
    public Integer getAnchorLength() { return anchorLength; }
    public void setAnchorLength(Integer anchorLength) { this.anchorLength = anchorLength; }
    public String getSelectedText() { return selectedText; }
    public void setSelectedText(String selectedText) { this.selectedText = selectedText; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public Integer getResolved() { return resolved; }
    public void setResolved(Integer resolved) { this.resolved = resolved; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
