package dev.breezes.settlements.application.ai.agenda;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * A Random with scripted nextInt(int) draws. Values are consumed in order for each bound; unscripted draws return
 * the configured lowest or highest value that bound permits.
 */
final class ScriptedRandom extends Random {

    private final boolean unscriptedDrawsAreHighest;
    private final Map<Integer, Deque<Integer>> scriptedValuesByBound = new HashMap<>();
    private int drawCount;

    private ScriptedRandom(boolean unscriptedDrawsAreHighest) {
        // Use a fixed seed so construction does not read the clock, even though bounded draws are scripted.
        super(0);
        this.unscriptedDrawsAreHighest = unscriptedDrawsAreHighest;
    }

    static ScriptedRandom alwaysLowest() {
        return new ScriptedRandom(false);
    }

    static ScriptedRandom alwaysHighest() {
        return new ScriptedRandom(true);
    }

    /**
     * Queues the values returned, in order, by draws with exactly this bound.
     */
    ScriptedRandom drawing(int bound, int... values) {
        Deque<Integer> queue = this.scriptedValuesByBound.computeIfAbsent(bound, ignored -> new ArrayDeque<>());
        for (int value : values) {
            queue.add(value);
        }
        return this;
    }

    /**
     * Returns how many bounded draws have been made.
     */
    int drawCount() {
        return this.drawCount;
    }

    @Override
    public int nextInt(int bound) {
        this.drawCount++;
        Deque<Integer> scripted = this.scriptedValuesByBound.get(bound);
        if (scripted != null && !scripted.isEmpty()) {
            return scripted.poll();
        }

        return this.unscriptedDrawsAreHighest ? bound - 1 : 0;
    }

}
