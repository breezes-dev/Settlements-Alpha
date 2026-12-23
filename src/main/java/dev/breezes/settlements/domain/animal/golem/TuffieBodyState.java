package dev.breezes.settlements.domain.animal.golem;

import dev.breezes.settlements.domain.time.ClockTicks;

/**
 * The physical state of a tuffie and the rules for that state. Timed states advance when their duration expires,
 * and releasing a fold starts the transition back to standing.
 */
public enum TuffieBodyState {

    /**
     * Upright and free to move.
     */
    ACTIVE,

    /**
     * Digging into the ground where it stands, until the dig has taken it out of sight. Then UNDERGROUND.
     */
    BURROWING,

    /**
     * Hidden long enough for a position update sent on the first underground tick to arrive before emergence.
     */
    UNDERGROUND,

    /**
     * Climbing out of the ground, until it stands upright. Then ACTIVE.
     */
    EMERGING,

    /**
     * Pulling in its arms and legs where it stands, until it rests as a block. Then FOLDED.
     */
    FOLDING,

    /**
     * Resting as a stone block, until its fold is released.
     */
    FOLDED,

    /**
     * Climbing out of block form, until it stands upright. Then ACTIVE.
     */
    UNFOLDING,

    /**
     * Tipping over onto its head, until it has landed. Then TOPPLED.
     */
    TOPPLING,

    /**
     * Upside down and struggling, until it starts to right itself. Then GETTING_UP, or HELPED_UP once a player helps.
     */
    TOPPLED,

    /**
     * Righting itself, from its first rock through the flip to standing. Then ACTIVE.
     */
    GETTING_UP,

    /**
     * Righting itself from the flip onward, after a player's help skipped the rocking. Then ACTIVE.
     */
    HELPED_UP,

    /**
     * Waking where it was carved. Then ACTIVE.
     */
    AWAKENING;

    /**
     * How far into the get-up clip the flip starts. A helped tuffie's clip starts here.
     */
    public static final ClockTicks GETUP_FLIP_OFFSET = ClockTicks.seconds(0.90);

    /**
     * How long a newborn tuffie takes to wake, which is the length of its awaken clip.
     */
    public static final ClockTicks AWAKENING_DURATION = ClockTicks.seconds(3.6);

    static final float TOPPLE_CHANCE_HEALTH_LOST = 4.0F;
    static final float TOPPLE_GUARANTEED_HEALTH_LOST = 6.0F;

    // Timed to the burrow_dig clip
    private static final ClockTicks DIG_UNTIL_OUT_OF_SIGHT = ClockTicks.seconds(1.30);
    private static final ClockTicks UNDERGROUND_TRAVEL = ClockTicks.seconds(0.5);
    // The whole burrow_emerge clip, which ends with a shake after the landing
    private static final ClockTicks EMERGE_UNTIL_UPRIGHT = ClockTicks.seconds(1.75);
    // The whole fold_to_block clip, which settles for a moment after the body touches down
    private static final ClockTicks FOLD_UNTIL_AT_REST = ClockTicks.seconds(1.0);
    // The whole unfold_from_block clip, which swings the arms out after the body is up
    private static final ClockTicks UNFOLD_UNTIL_UPRIGHT = ClockTicks.seconds(1.2);
    // The whole topple_fall clip, which flails for a moment after the head lands
    private static final ClockTicks TOPPLE_UNTIL_LANDED = ClockTicks.seconds(1.0);
    // Two runs of the looping topple_struggle clip
    private static final ClockTicks STRUGGLE_UNTIL_FLIP = ClockTicks.seconds(3.2);
    // The whole topple_getup clip, which ends with the tuffie standing
    private static final ClockTicks GETUP_UNTIL_UPRIGHT = ClockTicks.seconds(2.2);

    // Saved worlds hold these names, so they must never change
    private static final String ACTIVE_SAVE_NAME = "active";
    private static final String FOLDED_SAVE_NAME = "folded";

    private static final TuffieBodyState[] VALUES = values();

    /**
     * Returns whether the tuffie may move, by walking, by jumping, or when pushed.
     */
    public boolean allowsMovement() {
        return switch (this) {
            case ACTIVE -> true;
            case BURROWING, UNDERGROUND, EMERGING, FOLDING, FOLDED, UNFOLDING, TOPPLING, TOPPLED, GETTING_UP,
                 HELPED_UP, AWAKENING -> false;
        };
    }

    /**
     * Returns whether the tuffie is invulnerable to all damage except damage that bypasses invulnerability.
     */
    public boolean isInvulnerable() {
        return switch (this) {
            case ACTIVE, FOLDING, FOLDED, UNFOLDING, TOPPLING, TOPPLED, GETTING_UP, HELPED_UP -> false;
            case BURROWING, UNDERGROUND, EMERGING, AWAKENING -> true;
        };
    }

    /**
     * Returns whether the tuffie is visible, and so whether a crosshair or a projectile can hit it.
     */
    public boolean isVisible() {
        return switch (this) {
            case ACTIVE, BURROWING, EMERGING, FOLDING, FOLDED, UNFOLDING, TOPPLING, TOPPLED, GETTING_UP,
                 HELPED_UP, AWAKENING -> true;
            case UNDERGROUND -> false;
        };
    }

    /**
     * Returns whether the tuffie's hitbox is a cube as wide as the tuffie, rather than the box it stands in.
     */
    public boolean hasCubeHitbox() {
        return switch (this) {
            case FOLDED -> true;
            case ACTIVE, BURROWING, UNDERGROUND, EMERGING, FOLDING, UNFOLDING, TOPPLING, TOPPLED, GETTING_UP,
                 HELPED_UP, AWAKENING -> false;
        };
    }

    /**
     * Returns whether the tuffie's facing holds still, so neither its body nor its head turns.
     */
    public boolean holdsFacing() {
        return switch (this) {
            case FOLDING, FOLDED, TOPPLING, TOPPLED, GETTING_UP, HELPED_UP -> true;
            case ACTIVE, BURROWING, UNDERGROUND, EMERGING, UNFOLDING, AWAKENING -> false;
        };
    }

    /**
     * The next state once this state's duration expires. Untimed states and unexpired timed states stay unchanged.
     */
    public TuffieBodyState afterTicksInState(int ticksInState) {
        return switch (this) {
            case ACTIVE -> ACTIVE;
            case BURROWING -> ticksInState >= DIG_UNTIL_OUT_OF_SIGHT.getTicksAsInt() ? UNDERGROUND : BURROWING;
            case UNDERGROUND -> ticksInState >= UNDERGROUND_TRAVEL.getTicksAsInt() ? EMERGING : UNDERGROUND;
            case EMERGING -> ticksInState >= EMERGE_UNTIL_UPRIGHT.getTicksAsInt() ? ACTIVE : EMERGING;
            case FOLDING -> ticksInState >= FOLD_UNTIL_AT_REST.getTicksAsInt() ? FOLDED : FOLDING;
            case FOLDED -> FOLDED;
            case UNFOLDING -> ticksInState >= UNFOLD_UNTIL_UPRIGHT.getTicksAsInt() ? ACTIVE : UNFOLDING;
            case TOPPLING -> ticksInState >= TOPPLE_UNTIL_LANDED.getTicksAsInt() ? TOPPLED : TOPPLING;
            case TOPPLED -> ticksInState >= STRUGGLE_UNTIL_FLIP.getTicksAsInt() ? GETTING_UP : TOPPLED;
            case GETTING_UP -> ticksInState >= GETUP_UNTIL_UPRIGHT.getTicksAsInt() ? ACTIVE : GETTING_UP;
            case HELPED_UP -> ticksInState >= GETUP_UNTIL_UPRIGHT.getTicksAsInt() - GETUP_FLIP_OFFSET.getTicksAsInt()
                    ? ACTIVE : HELPED_UP;
            case AWAKENING -> ticksInState >= AWAKENING_DURATION.getTicksAsInt() ? ACTIVE : AWAKENING;
        };
    }

    /**
     * Returns whether the tuffie is toppled, from the moment it tips until it stands again.
     */
    public boolean isDown() {
        return switch (this) {
            case TOPPLING, TOPPLED, GETTING_UP, HELPED_UP -> true;
            case ACTIVE, BURROWING, UNDERGROUND, EMERGING, FOLDING, FOLDED, UNFOLDING, AWAKENING -> false;
        };
    }

    /**
     * TOPPLING if a standing tuffie took a heavy enough hit, otherwise the current state. A hit that took more than
     * {@link #TOPPLE_CHANCE_HEALTH_LOST} topples it half the time, and one that took at least
     * {@link #TOPPLE_GUARANTEED_HEALTH_LOST} always does.
     *
     * @param healthLost the health the hit actually took, after armor and absorption
     * @param chanceRoll a random value from zero, inclusive, to one, exclusive
     */
    public TuffieBodyState afterDamageTaken(float healthLost, float chanceRoll) {
        if (this != ACTIVE) {
            return this;
        }

        boolean guaranteed = healthLost >= TOPPLE_GUARANTEED_HEALTH_LOST;
        boolean byChance = healthLost > TOPPLE_CHANCE_HEALTH_LOST && chanceRoll < 0.5F;
        return guaranteed || byChance ? TOPPLING : this;
    }

    /**
     * HELPED_UP if the tuffie is struggling, otherwise the current state.
     */
    public TuffieBodyState afterHelped() {
        return this == TOPPLED ? HELPED_UP : this;
    }

    /**
     * UNFOLDING if the tuffie is folding or folded, otherwise the current state.
     */
    public TuffieBodyState afterFoldReleased() {
        return switch (this) {
            case FOLDING, FOLDED -> UNFOLDING;
            case ACTIVE, BURROWING, UNDERGROUND, EMERGING, UNFOLDING, TOPPLING, TOPPLED, GETTING_UP, HELPED_UP,
                 AWAKENING -> this;
        };
    }

    /**
     * The save name for this state. Only FOLDED keeps its own name. All other states save as ACTIVE so a loaded
     * tuffie never starts partway through a transition.
     */
    public String toSaveName() {
        return switch (this) {
            case FOLDED -> FOLDED_SAVE_NAME;
            case ACTIVE, BURROWING, UNDERGROUND, EMERGING, FOLDING, UNFOLDING, TOPPLING, TOPPLED, GETTING_UP,
                 HELPED_UP, AWAKENING -> ACTIVE_SAVE_NAME;
        };
    }

    /**
     * The saved body state, or ACTIVE for an unknown name.
     */
    public static TuffieBodyState fromSaveName(String saveName) {
        return FOLDED_SAVE_NAME.equals(saveName) ? FOLDED : ACTIVE;
    }

    public byte toNetworkByte() {
        return (byte) this.ordinal();
    }

    /**
     * The body state encoded by the byte, or ACTIVE for an unknown value.
     */
    public static TuffieBodyState fromNetworkByte(byte encoded) {
        int index = Byte.toUnsignedInt(encoded);
        if (index >= VALUES.length) {
            return ACTIVE;
        }

        return VALUES[index];
    }

}
