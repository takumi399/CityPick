package com.citypick.domain.vo;

public class FollowResultVO {
    private boolean followed;
    private long followerCount;
    private long followingCount;

    public FollowResultVO() {}

    public FollowResultVO(boolean followed, long followerCount, long followingCount) {
        this.followed = followed;
        this.followerCount = followerCount;
        this.followingCount = followingCount;
    }

    public boolean isFollowed() { return followed; }
    public void setFollowed(boolean followed) { this.followed = followed; }
    public long getFollowerCount() { return followerCount; }
    public void setFollowerCount(long followerCount) { this.followerCount = followerCount; }
    public long getFollowingCount() { return followingCount; }
    public void setFollowingCount(long followingCount) { this.followingCount = followingCount; }
}
