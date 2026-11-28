package com.citypick.domain.vo;

import java.time.LocalDateTime;
import java.util.List;

public class CommentVO {
    private Long id;
    private Long noteId;
    private Long userId;
    private Long rootId;
    private Long replyToUserId;
    private String content;
    private String status;
    private LocalDateTime createdAt;
    private UserSummaryVO user;
    private UserSummaryVO replyToUser;
    private List<CommentVO> replies;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getNoteId() { return noteId; }
    public void setNoteId(Long noteId) { this.noteId = noteId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getRootId() { return rootId; }
    public void setRootId(Long rootId) { this.rootId = rootId; }
    public Long getReplyToUserId() { return replyToUserId; }
    public void setReplyToUserId(Long replyToUserId) { this.replyToUserId = replyToUserId; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public UserSummaryVO getUser() { return user; }
    public void setUser(UserSummaryVO user) { this.user = user; }
    public UserSummaryVO getReplyToUser() { return replyToUser; }
    public void setReplyToUser(UserSummaryVO replyToUser) { this.replyToUser = replyToUser; }
    public List<CommentVO> getReplies() { return replies; }
    public void setReplies(List<CommentVO> replies) { this.replies = replies; }
}
