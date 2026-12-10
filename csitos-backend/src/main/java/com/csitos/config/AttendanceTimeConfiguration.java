package com.csitos.config;

import com.csitos.attendance.util.AttendanceTime;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AttendanceTimeConfiguration {
    public AttendanceTimeConfiguration(@Value("${app.time-zone:Asia/Kolkata}") String timeZone) {
        AttendanceTime.configure(ZoneId.of(timeZone));
    }
}
