package dev.breezes.settlements.domain.ai.memory;

import dev.breezes.settlements.domain.time.ClockTicks;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.Level;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Descriptor for a named agent memory slot.
 */
public sealed interface MemoryType<T> permits MemoryType.VanillaMemoryType, MemoryType.DecayingSpatialMemoryType {

    String identifier();

    /**
     * Returns this memory's value from the given access, or empty when no value is available.
     */
    Optional<T> read(@Nonnull MemoryAccess access);

    /**
     * Writes a value to this memory.
     *
     * @throws UnsupportedOperationException if this is a decaying spatial memory
     */
    void write(@Nonnull MemoryAccess access, @Nonnull T value);

    /**
     * Writes a value that expires after the given duration.
     *
     * @param expirationTicks duration in simulation ticks, not an absolute timestamp
     * @throws UnsupportedOperationException if this is a decaying spatial memory
     */
    void write(@Nonnull MemoryAccess access, @Nonnull T value, long expirationTicks);

    /**
     * Clears this memory from the given access.
     */
    void clear(@Nonnull MemoryAccess access);

    /**
     * Creates a memory descriptor backed by a vanilla memory module.
     *
     * @param moduleTypeSupplier resolves the module on demand; retained without being evaluated during construction
     */
    static <T> VanillaMemoryType<T> vanillaBacked(@Nonnull String identifier,
                                                  @Nonnull Supplier<MemoryModuleType<T>> moduleTypeSupplier) {
        return new VanillaMemoryType<>(identifier, moduleTypeSupplier);
    }

    /**
     * Creates a descriptor for decaying spatial observations.
     *
     * @param retention  maximum age since a site's last observation, measured in world game ticks
     * @param maxEntries maximum remembered sites; must be at least 1
     * @throws IllegalArgumentException if maxEntries is less than 1
     */
    static DecayingSpatialMemoryType decaying(@Nonnull String identifier,
                                              @Nonnull ClockTicks retention,
                                              int maxEntries) {
        if (maxEntries < 1) {
            throw new IllegalArgumentException("maxEntries must be at least 1, got " + maxEntries + " for '" + identifier + "'");
        }
        return new DecayingSpatialMemoryType(identifier, retention.getTicks(), maxEntries);
    }

    /**
     * Memory slot backed by a vanilla memory module.
     */
    record VanillaMemoryType<T>(String identifier,
                                Supplier<MemoryModuleType<T>> moduleTypeSupplier) implements MemoryType<T> {

        /**
         * Resolves and returns the backing vanilla memory module.
         */
        public MemoryModuleType<T> getModuleType() {
            return this.moduleTypeSupplier.get();
        }

        @Override
        public Optional<T> read(@Nonnull MemoryAccess access) {
            return access.vanillaGet(this.moduleTypeSupplier.get());
        }

        @Override
        public void write(@Nonnull MemoryAccess access, @Nonnull T value) {
            access.vanillaSet(this.moduleTypeSupplier.get(), value);
        }

        @Override
        public void write(@Nonnull MemoryAccess access, @Nonnull T value, long expirationTicks) {
            access.vanillaSet(this.moduleTypeSupplier.get(), value, expirationTicks);
        }

        @Override
        public void clear(@Nonnull MemoryAccess access) {
            access.vanillaErase(this.moduleTypeSupplier.get());
        }

    }

    /**
     * Memory of spatial observations that expire individually.
     */
    record DecayingSpatialMemoryType(String identifier,
                                     long retentionTicks,
                                     int maxEntries) implements MemoryType<List<GlobalPos>> {

        /**
         * Returns non-expired sites in no specified order, or empty if none remain or no server dimension is available.
         */
        @Override
        public Optional<List<GlobalPos>> read(@Nonnull MemoryAccess access) {
            // Spatial positions need a dimension before they can be exposed as GlobalPos.
            @Nullable
            ResourceKey<Level> dimension = access.serverDimensionOrNull();
            if (dimension == null) {
                return Optional.empty();
            }

            return access.decayingStore().getSpatialMemory(this, dimension, access.nowTick());
        }

        @Override
        public void write(@Nonnull MemoryAccess access, @Nonnull List<GlobalPos> value) {
            // Replacing the list would discard remembered sites whose absence has not been confirmed.
            throw new UnsupportedOperationException(
                    "Decaying memory '" + this.identifier + "' must be written via IBrain.updateSites, not setMemory");
        }

        @Override
        public void write(@Nonnull MemoryAccess access, @Nonnull List<GlobalPos> value, long expirationTicks) {
            throw new UnsupportedOperationException(
                    "Decaying memory '" + this.identifier + "' does not support timed setMemory");
        }

        @Override
        public void clear(@Nonnull MemoryAccess access) {
            access.decayingStore().clearSpatialMemory(this);
        }

    }

}
