package com.csitos.attendance.util;

import java.time.LocalDateTime;
import java.time.ZoneId;

public final class AttendanceTime {
    private static volatile ZoneId zone = ZoneId.systemDefault();
    private AttendanceTime() { }
    public static void configure(ZoneId configuredZone) { zone = configuredZone; }
    public static LocalDateTime now() { return LocalDateTime.now(zone); }
}
