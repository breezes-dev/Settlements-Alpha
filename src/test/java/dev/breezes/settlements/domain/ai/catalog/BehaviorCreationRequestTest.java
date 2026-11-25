package dev.breezes.settlements.domain.ai.catalog;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class BehaviorCreationRequestTest {

    @Test
    void rejectsRequestsWithoutAnInvocation() {
        assertThrows(NullPointerException.class, () -> BehaviorCreationRequest.builder().build());
    }

}
