package com.citypick.common;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

public final class TimeUtils {
    public static final ZoneId APP_ZONE = ZoneId.of("Asia/Shanghai");

    private TimeUtils() {}

    public static LocalDateTime now() {
        return LocalDateTime.now(APP_ZONE).truncatedTo(ChronoUnit.MILLIS);
    }

    public static long toEpochMilli(LocalDateTime time) {
        if (time == null) {
            return 0L;
        }
        return time.atZone(APP_ZONE).toInstant().toEpochMilli();
    }

    public static LocalDateTime fromEpochMilli(long epochMilli) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMilli), APP_ZONE);
    }
}
