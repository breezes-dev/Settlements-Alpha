package dev.breezes.settlements.domain.animation;

public enum AnimationArchetype {

    NONE,
    SWING_HEAVY,
    CAST,
    REEL_IN,
    REEL_OUT,
    POINT,
    INTERACT,
    SURVEY_WITH_SPYGLASS,
    WRITE_TO_MAP,
    EAT,
    WAVE,
    PICK_UP,
    HARVEST,
    FISHING_WAIT,
    THROW,
    SLEEP,
    REPAIR_IRON_GOLEM,
    DIG,
    TILL,
    FORGE,
    READ_BOOK,
    SIGHT_WITH_SPYGLASS,
    BIND_VEXES,
    CARVE,
    ;

    private static final AnimationArchetype[] VALUES = values();

    public byte toNetworkByte() {
        return (byte) this.ordinal();
    }

    public static AnimationArchetype fromNetworkByte(byte encoded) {
        int index = Byte.toUnsignedInt(encoded);
        if (index >= VALUES.length) {
            return NONE;
        }

        return VALUES[index];
    }

}
