package com.citypick.domain.vo;

import java.util.List;

public class NoteDetailVO extends NoteCardVO {
    private String content;
    private List<String> images;
    private Boolean authorFollowed;

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public List<String> getImages() { return images; }
    public void setImages(List<String> images) { this.images = images; }
    public Boolean getAuthorFollowed() { return authorFollowed; }
    public void setAuthorFollowed(Boolean authorFollowed) { this.authorFollowed = authorFollowed; }
}
