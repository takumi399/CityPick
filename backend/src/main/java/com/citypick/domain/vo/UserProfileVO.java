package com.citypick.domain.vo;

import java.util.List;

public class UserProfileVO {
    private UserSummaryVO user;
    private long publishedNoteCount;
    private long followingCount;
    private long followerCount;
    private long receivedLikeCount;
    private Boolean followedByMe;
    private long mutualFollowingCount;
    private List<UserSummaryVO> mutualFollowingPreview;

    public UserSummaryVO getUser() { return user; }
    public void setUser(UserSummaryVO user) { this.user = user; }
    public long getPublishedNoteCount() { return publishedNoteCount; }
    public void setPublishedNoteCount(long publishedNoteCount) { this.publishedNoteCount = publishedNoteCount; }
    public long getFollowingCount() { return followingCount; }
    public void setFollowingCount(long followingCount) { this.followingCount = followingCount; }
    public long getFollowerCount() { return followerCount; }
    public void setFollowerCount(long followerCount) { this.followerCount = followerCount; }
    public long getReceivedLikeCount() { return receivedLikeCount; }
    public void setReceivedLikeCount(long receivedLikeCount) { this.receivedLikeCount = receivedLikeCount; }
    public Boolean getFollowedByMe() { return followedByMe; }
    public void setFollowedByMe(Boolean followedByMe) { this.followedByMe = followedByMe; }
    public long getMutualFollowingCount() { return mutualFollowingCount; }
    public void setMutualFollowingCount(long mutualFollowingCount) { this.mutualFollowingCount = mutualFollowingCount; }
    public List<UserSummaryVO> getMutualFollowingPreview() { return mutualFollowingPreview; }
    public void setMutualFollowingPreview(List<UserSummaryVO> mutualFollowingPreview) { this.mutualFollowingPreview = mutualFollowingPreview; }
}
