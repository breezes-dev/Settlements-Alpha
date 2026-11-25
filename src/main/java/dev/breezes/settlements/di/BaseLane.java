package dev.breezes.settlements.di;

import jakarta.inject.Qualifier;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/**
 * Dagger qualifier for set multibinding contributions included in the catalog regardless of whether the MONOLOGUE
 * capability is enabled.
 */
@Qualifier
@Documented
@Retention(RetentionPolicy.RUNTIME)
public @interface BaseLane {
}
