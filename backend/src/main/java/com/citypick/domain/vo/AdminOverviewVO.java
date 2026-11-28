package com.citypick.domain.vo;

import java.util.List;

public class AdminOverviewVO {
    private KpiVO kpis;
    private List<DailyTrendVO> dailyTrend;
    private List<ChannelStatVO> channelShare;
    private List<HotTopItemVO> hotTop5;

    public static class KpiVO {
        private long totalUsers;
        private long activeUsers;
        private long totalNotes;
        private long publishedNotes;
        private long hiddenNotes;
        private long totalInteractions;
        private long totalLikes;
        private long totalBookmarks;
        private long totalComments;

        public long getTotalUsers() { return totalUsers; }
        public void setTotalUsers(long totalUsers) { this.totalUsers = totalUsers; }
        public long getActiveUsers() { return activeUsers; }
        public void setActiveUsers(long activeUsers) { this.activeUsers = activeUsers; }
        public long getTotalNotes() { return totalNotes; }
        public void setTotalNotes(long totalNotes) { this.totalNotes = totalNotes; }
        public long getPublishedNotes() { return publishedNotes; }
        public void setPublishedNotes(long publishedNotes) { this.publishedNotes = publishedNotes; }
        public long getHiddenNotes() { return hiddenNotes; }
        public void setHiddenNotes(long hiddenNotes) { this.hiddenNotes = hiddenNotes; }
        public long getTotalInteractions() { return totalInteractions; }
        public void setTotalInteractions(long totalInteractions) { this.totalInteractions = totalInteractions; }
        public long getTotalLikes() { return totalLikes; }
        public void setTotalLikes(long totalLikes) { this.totalLikes = totalLikes; }
        public long getTotalBookmarks() { return totalBookmarks; }
        public void setTotalBookmarks(long totalBookmarks) { this.totalBookmarks = totalBookmarks; }
        public long getTotalComments() { return totalComments; }
        public void setTotalComments(long totalComments) { this.totalComments = totalComments; }
    }

    public static class DailyTrendVO {
        private String date;
        private long publishedCount;
        private long interactionCount;
        private long newComments;
        private long newLikes;

        public String getDate() { return date; }
        public void setDate(String date) { this.date = date; }
        public long getPublishedCount() { return publishedCount; }
        public void setPublishedCount(long publishedCount) { this.publishedCount = publishedCount; }
        public long getInteractionCount() { return interactionCount; }
        public void setInteractionCount(long interactionCount) { this.interactionCount = interactionCount; }
        public long getNewComments() { return newComments; }
        public void setNewComments(long newComments) { this.newComments = newComments; }
        public long getNewLikes() { return newLikes; }
        public void setNewLikes(long newLikes) { this.newLikes = newLikes; }
    }

    public static class ChannelStatVO {
        private Long channelId;
        private String channelName;
        private long noteCount;

        public Long getChannelId() { return channelId; }
        public void setChannelId(Long channelId) { this.channelId = channelId; }
        public String getChannelName() { return channelName; }
        public void setChannelName(String channelName) { this.channelName = channelName; }
        public long getNoteCount() { return noteCount; }
        public void setNoteCount(long noteCount) { this.noteCount = noteCount; }
    }

    public static class HotTopItemVO {
        private Long noteId;
        private String title;
        private String spot;
        private Double hotScore;
        private Integer likeCount;
        private Integer bookmarkCount;
        private Integer commentCount;

        public Long getNoteId() { return noteId; }
        public void setNoteId(Long noteId) { this.noteId = noteId; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getSpot() { return spot; }
        public void setSpot(String spot) { this.spot = spot; }
        public Double getHotScore() { return hotScore; }
        public void setHotScore(Double hotScore) { this.hotScore = hotScore; }
        public Integer getLikeCount() { return likeCount; }
        public void setLikeCount(Integer likeCount) { this.likeCount = likeCount; }
        public Integer getBookmarkCount() { return bookmarkCount; }
        public void setBookmarkCount(Integer bookmarkCount) { this.bookmarkCount = bookmarkCount; }
        public Integer getCommentCount() { return commentCount; }
        public void setCommentCount(Integer commentCount) { this.commentCount = commentCount; }
    }

    public KpiVO getKpis() { return kpis; }
    public void setKpis(KpiVO kpis) { this.kpis = kpis; }
    public List<DailyTrendVO> getDailyTrend() { return dailyTrend; }
    public void setDailyTrend(List<DailyTrendVO> dailyTrend) { this.dailyTrend = dailyTrend; }
    public List<ChannelStatVO> getChannelShare() { return channelShare; }
    public void setChannelShare(List<ChannelStatVO> channelShare) { this.channelShare = channelShare; }
    public List<HotTopItemVO> getHotTop5() { return hotTop5; }
    public void setHotTop5(List<HotTopItemVO> hotTop5) { this.hotTop5 = hotTop5; }
}
