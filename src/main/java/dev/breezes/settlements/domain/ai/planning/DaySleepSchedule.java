package dev.breezes.settlements.domain.ai.planning;

import dev.breezes.settlements.domain.time.CivilTimeOfDay;
import dev.breezes.settlements.domain.time.GameTicks;
import dev.breezes.settlements.domain.time.TimeOfDay;
import lombok.Builder;
import org.apache.commons.lang3.Validate;

import javax.annotation.Nonnull;

/**
 * A villager's sleep schedule for one planned calendar day. Exact times apply a shared personal offset to nominal
 * half-hour times and remain within their respective civil days.
 *
 * @param nominalWake     the nominal wake this day was planned against, strictly before nominalBedtime
 * @param nominalBedtime  the nominal bedtime on the same civil day, at or before LATEST_BEDTIME
 * @param nominalNextWake the nominal wake on the following calendar day, at or before LATEST_WAKE
 * @param wakeSleepOffset the signed wake and sleep offset; any representable duration is accepted
 */
@Builder
public record DaySleepSchedule(
        TimeOfDay nominalWake,
        TimeOfDay nominalBedtime,
        TimeOfDay nominalNextWake,
        GameTicks wakeSleepOffset
) {

    /**
     * Latest wake that leaves a later half-hour bedtime on the same day.
     */
    public static final TimeOfDay LATEST_WAKE = TimeOfDay.AT_23_00;

    /**
     * Latest bedtime on a civil day.
     */
    public static final TimeOfDay LATEST_BEDTIME = TimeOfDay.AT_23_30;

    private static final CivilTimeOfDay EARLIEST_EXACT_WAKE = CivilTimeOfDay.of(TimeOfDay.AT_00_00);
    private static final CivilTimeOfDay LATEST_EXACT_WAKE = CivilTimeOfDay.of(LATEST_WAKE);
    // Both bedtime clamp bounds must be later than the wake bounds so extreme offsets cannot make the times equal.
    private static final CivilTimeOfDay EARLIEST_EXACT_BEDTIME = CivilTimeOfDay.of(TimeOfDay.AT_00_30);
    private static final CivilTimeOfDay LATEST_EXACT_BEDTIME = CivilTimeOfDay.of(LATEST_BEDTIME);

    public DaySleepSchedule {
        Validate.notNull(nominalWake, "Sleep schedule nominal wake must not be null");
        Validate.notNull(nominalBedtime, "Sleep schedule nominal bedtime must not be null");
        Validate.notNull(nominalNextWake, "Sleep schedule nominal next wake must not be null");
        Validate.notNull(wakeSleepOffset, "Sleep schedule wake and sleep offset must not be null");
        Validate.isTrue(CivilTimeOfDay.of(nominalBedtime).isAfter(CivilTimeOfDay.of(nominalWake)),
                "Sleep schedule nominal bedtime %s must be after nominal wake %s", nominalBedtime, nominalWake);
        Validate.isTrue(!CivilTimeOfDay.of(nominalBedtime).isAfter(LATEST_EXACT_BEDTIME),
                "Sleep schedule nominal bedtime %s must be at or before %s", nominalBedtime, LATEST_BEDTIME);
        Validate.isTrue(!CivilTimeOfDay.of(nominalNextWake).isAfter(LATEST_EXACT_WAKE),
                "Sleep schedule nominal next wake %s must be at or before %s", nominalNextWake, LATEST_WAKE);
    }

    /**
     * Returns the preferred nominal bedtime when it is after the nominal wake, otherwise LATEST_BEDTIME.
     *
     * @throws IllegalArgumentException if the nominal wake is after LATEST_WAKE
     */
    public static TimeOfDay validNominalBedtimeAfter(@Nonnull TimeOfDay nominalWake,
                                                     @Nonnull TimeOfDay preferredNominalBedtime) {
        Validate.isTrue(!CivilTimeOfDay.of(nominalWake).isAfter(LATEST_EXACT_WAKE),
                "Sleep schedule nominal wake %s must be at or before %s", nominalWake, LATEST_WAKE);
        boolean isAfterWake = CivilTimeOfDay.of(preferredNominalBedtime).isAfter(CivilTimeOfDay.of(nominalWake));
        return isAfterWake ? preferredNominalBedtime : LATEST_BEDTIME;
    }

    /**
     * Returns the exact wake for this day: the nominal wake plus the offset, clamped to the range from 00:00 to
     * LATEST_WAKE. Each call may allocate.
     */
    public CivilTimeOfDay wake() {
        return this.exactWakeFor(this.nominalWake);
    }

    /**
     * Returns the exact bedtime: the nominal bedtime plus the offset, clamped to the range from 00:30 to
     * LATEST_BEDTIME. It is always after the exact wake. Each call may allocate.
     */
    public CivilTimeOfDay bedtime() {
        return CivilTimeOfDay.of(this.nominalBedtime)
                .plusClamped(this.wakeSleepOffset, EARLIEST_EXACT_BEDTIME, LATEST_EXACT_BEDTIME);
    }

    /**
     * Returns the exact wake on the following calendar day: the nominal next wake plus the offset, clamped like the
     * exact wake. It equals the following day's exact wake when that day is planned against this nominal next wake
     * with the same offset. Each call may allocate.
     */
    public CivilTimeOfDay nextWake() {
        return this.exactWakeFor(this.nominalNextWake);
    }

    private CivilTimeOfDay exactWakeFor(@Nonnull TimeOfDay nominal) {
        return CivilTimeOfDay.of(nominal).plusClamped(this.wakeSleepOffset, EARLIEST_EXACT_WAKE, LATEST_EXACT_WAKE);
    }

}
