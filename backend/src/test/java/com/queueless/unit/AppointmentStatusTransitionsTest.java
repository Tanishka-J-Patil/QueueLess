package com.queueless.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.queueless.enums.AppointmentStatus;
import com.queueless.exception.ApiException;
import com.queueless.service.AppointmentStatusTransitions;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AppointmentStatusTransitionsTest {

    private static final Map<AppointmentStatus, Set<AppointmentStatus>> EXPECTED = new EnumMap<>(AppointmentStatus.class);

    static {
        EXPECTED.put(AppointmentStatus.BOOKED, EnumSet.of(
                AppointmentStatus.CHECKED_IN, AppointmentStatus.CANCELLED, AppointmentStatus.NO_SHOW));
        EXPECTED.put(AppointmentStatus.CHECKED_IN, EnumSet.of(
                AppointmentStatus.WAITING, AppointmentStatus.CANCELLED, AppointmentStatus.NO_SHOW));
        EXPECTED.put(AppointmentStatus.WAITING, EnumSet.of(
                AppointmentStatus.SERVING, AppointmentStatus.CANCELLED, AppointmentStatus.NO_SHOW));
        EXPECTED.put(AppointmentStatus.SERVING, EnumSet.of(AppointmentStatus.COMPLETED));
        EXPECTED.put(AppointmentStatus.COMPLETED, EnumSet.noneOf(AppointmentStatus.class));
        EXPECTED.put(AppointmentStatus.CANCELLED, EnumSet.noneOf(AppointmentStatus.class));
        EXPECTED.put(AppointmentStatus.NO_SHOW, EnumSet.noneOf(AppointmentStatus.class));
    }

    @Test
    void validatesAllFromToPairs() {
        for (AppointmentStatus from : AppointmentStatus.values()) {
            for (AppointmentStatus to : AppointmentStatus.values()) {
                boolean expectedAllowed = EXPECTED.get(from).contains(to);
                assertEquals(
                        expectedAllowed,
                        AppointmentStatusTransitions.isAllowed(from, to),
                        () -> "Unexpected transition result for " + from + " -> " + to
                );
                if (!expectedAllowed) {
                    ApiException ex = assertThrows(
                            ApiException.class,
                            () -> AppointmentStatusTransitions.assertAllowed(from, to)
                    );
                    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
                } else {
                    AppointmentStatusTransitions.assertAllowed(from, to);
                }
            }
        }
    }
}
