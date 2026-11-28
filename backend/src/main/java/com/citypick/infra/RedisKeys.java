package com.citypick.infra;

public final class RedisKeys {
    private RedisKeys() {}

    public static String authBlacklist(String jti) {
        return "cp:auth:blacklist:" + jti;
    }

    public static String userDisabled(Long userId) {
        return "cp:user:disabled:" + userId;
    }

    public static String noteDetail(Long noteId) {
        return "cp:note:detail:" + noteId;
    }

    public static String noteDetailLock(Long noteId) {
        return "cp:lock:note:detail:" + noteId;
    }

    public static String noteViewDedup(Long noteId, String viewerKey) {
        return "cp:note:view:" + noteId + ":" + viewerKey;
    }

    public static String feedInbox(Long userId) {
        return "cp:feed:inbox:" + userId;
    }

    public static final String HOT_NOTES_7D = "cp:hot:notes:7d";

    public static String userFollowing(Long userId) {
        return "cp:user:following:" + userId;
    }

    public static String userFollowingReady(Long userId) {
        return "cp:user:following:ready:" + userId;
    }

    public static String rateLimit(String key, String identity) {
        return "cp:ratelimit:" + key + ":" + identity;
    }

    public static String resubmit(String identity, String signature) {
        return "cp:resubmit:" + identity + ":" + signature;
    }
}
