package dev.breezes.settlements.domain.ai.execution;

/**
 * Identity of one installed foreground run. Ids compare only for equality; their values carry no order.
 *
 * @param value the identifying number, unique among the runs of one issuer
 */
public record ForegroundRunId(long value) {
}
