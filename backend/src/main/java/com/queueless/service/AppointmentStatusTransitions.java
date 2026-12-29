package com.queueless.service;

import com.queueless.enums.AppointmentStatus;
import com.queueless.exception.ApiException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;

public final class AppointmentStatusTransitions {

    private static final Map<AppointmentStatus, Set<AppointmentStatus>> ALLOWED = new EnumMap<>(AppointmentStatus.class);

    static {
        ALLOWED.put(AppointmentStatus.BOOKED, EnumSet.of(
                AppointmentStatus.CHECKED_IN,
                AppointmentStatus.CANCELLED,
                AppointmentStatus.NO_SHOW
        ));
        ALLOWED.put(AppointmentStatus.CHECKED_IN, EnumSet.of(
                AppointmentStatus.WAITING,
                AppointmentStatus.CANCELLED,
                AppointmentStatus.NO_SHOW
        ));
        ALLOWED.put(AppointmentStatus.WAITING, EnumSet.of(
                AppointmentStatus.SERVING,
                AppointmentStatus.CANCELLED,
                AppointmentStatus.NO_SHOW
        ));
        ALLOWED.put(AppointmentStatus.SERVING, EnumSet.of(AppointmentStatus.COMPLETED));
        ALLOWED.put(AppointmentStatus.COMPLETED, EnumSet.noneOf(AppointmentStatus.class));
        ALLOWED.put(AppointmentStatus.CANCELLED, EnumSet.noneOf(AppointmentStatus.class));
        ALLOWED.put(AppointmentStatus.NO_SHOW, EnumSet.noneOf(AppointmentStatus.class));
    }

    public static final Set<AppointmentStatus> ACTIVE_STATUSES = EnumSet.of(
            AppointmentStatus.BOOKED,
            AppointmentStatus.CHECKED_IN,
            AppointmentStatus.WAITING,
            AppointmentStatus.SERVING
    );

    private AppointmentStatusTransitions() {
    }

    public static boolean isAllowed(AppointmentStatus from, AppointmentStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public static void assertAllowed(AppointmentStatus from, AppointmentStatus to) {
        if (!isAllowed(from, to)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRANSITION",
                    "Cannot transition status from " + from + " to " + to
            );
        }
    }
}
