package dev.breezes.settlements.application.ui.book.goods;

import dev.breezes.settlements.domain.entities.VillagerProfessionKey;
import dev.breezes.settlements.domain.time.ClockTicks;
import lombok.AccessLevel;
import lombok.Getter;

import javax.annotation.Nullable;

/**
 * Goods publishing state for one book session. It keeps the last checked inputs separate from the last sent snapshots
 * and is confined to the server thread.
 */
final class VillagerGoodsPublishState {

    static final int CHECK_INTERVAL_TICKS = ClockTicks.of(10).getTicksAsInt();

    private long nextCheckGameTime;
    /**
     * Whether sending stopped for the session after a failure.
     */
    @Getter(AccessLevel.PACKAGE)
    private boolean stopped;

    private int lastCheckedPurseEmeralds;
    private int lastCheckedBackpackVersion;
    @Nullable
    private VillagerBelongingsSnapshot lastSentBelongings;

    @Nullable
    private VillagerProfessionKey lastCheckedProfession;
    private int lastCheckedSupplyDemandBackpackVersion;
    private boolean supplyDemandRebuildMarked;
    @Nullable
    private VillagerSupplyDemandSnapshot lastSentSupplyDemand;

    /**
     * Whether the check is due at the game time. A new state is due at once.
     */
    boolean isCheckDue(long gameTime) {
        return !this.stopped && gameTime >= this.nextCheckGameTime;
    }

    /**
     * Schedules the next check one interval after the game time.
     */
    void scheduleNextCheck(long gameTime) {
        this.nextCheckGameTime = gameTime + CHECK_INTERVAL_TICKS;
    }

    /**
     * Stops all further sends for the session. A stopped session is never due.
     */
    void stopSending() {
        this.stopped = true;
    }

    /**
     * Records both inputs and returns whether either changed since the previous check or no snapshot has been sent yet.
     * After the first send, reports each input change once, even if it leaves the snapshot unchanged. Allocation-free.
     */
    boolean recordBelongingsInputsAndCheckBuildDue(int purseEmeralds, int backpackVersion) {
        boolean moved = this.lastSentBelongings == null
                || purseEmeralds != this.lastCheckedPurseEmeralds
                || backpackVersion != this.lastCheckedBackpackVersion;
        this.lastCheckedPurseEmeralds = purseEmeralds;
        this.lastCheckedBackpackVersion = backpackVersion;
        return moved;
    }

    /**
     * Whether the snapshot differs from the last one sent or no snapshot has been sent yet.
     */
    boolean differsFromLastSentBelongings(VillagerBelongingsSnapshot built) {
        return !built.equals(this.lastSentBelongings);
    }

    void recordBelongingsSent(VillagerBelongingsSnapshot sent) {
        this.lastSentBelongings = sent;
    }

    /**
     * Marks supply and demand for a build at the next check regardless of the inputs. Multiple marks before the check
     * count as one.
     */
    void markSupplyDemandForRebuild() {
        this.supplyDemandRebuildMarked = true;
    }

    /**
     * Records the profession and backpack version even when no build is due. Returns whether a build is due because an
     * input changed, a reload is marked, or no supply and demand snapshot has been sent yet. Compares the profession by
     * identity and consumes any pending reload mark. Allocation-free.
     */
    boolean recordSupplyDemandInputsAndCheckBuildDue(VillagerProfessionKey profession, int backpackVersion) {
        boolean moved = this.lastSentSupplyDemand == null
                || this.supplyDemandRebuildMarked
                || profession != this.lastCheckedProfession
                || backpackVersion != this.lastCheckedSupplyDemandBackpackVersion;
        this.supplyDemandRebuildMarked = false;
        this.lastCheckedProfession = profession;
        this.lastCheckedSupplyDemandBackpackVersion = backpackVersion;
        return moved;
    }

    /**
     * Whether the snapshot differs from the last one sent or no snapshot has been sent yet.
     */
    boolean differsFromLastSentSupplyDemand(VillagerSupplyDemandSnapshot built) {
        return !built.equals(this.lastSentSupplyDemand);
    }

    void recordSupplyDemandSent(VillagerSupplyDemandSnapshot sent) {
        this.lastSentSupplyDemand = sent;
    }

}
