package com.citypick.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public class NoteSaveRequest {
    @NotBlank(message = "标题不能为空")
    @Size(max = 120, message = "标题不能超过 120 个字符")
    private String title;

    @NotBlank(message = "正文不能为空")
    private String content;

    @NotNull(message = "请选择频道")
    private Long channelId;

    @Size(max = 120, message = "地点不能超过 120 个字符")
    private String spot;

    @Size(max = 6, message = "每篇笔记最多上传 6 张配图")
    private List<String> imageUrls;

    @Size(max = 8, message = "每篇笔记最多添加 8 个标签")
    private List<String> tags;

    private Boolean publish;
    private String status;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public Long getChannelId() { return channelId; }
    public void setChannelId(Long channelId) { this.channelId = channelId; }
    public String getSpot() { return spot; }
    public void setSpot(String spot) { this.spot = spot; }
    public List<String> getImageUrls() { return imageUrls; }
    public void setImageUrls(List<String> imageUrls) { this.imageUrls = imageUrls; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    public Boolean getPublish() { return publish; }
    public void setPublish(Boolean publish) { this.publish = publish; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public boolean resolvePublishFlag() {
        if (publish != null) {
            return publish;
        }
        if (status != null) {
            return "PUBLISHED".equalsIgnoreCase(status.trim());
        }
        return true;
    }
}
