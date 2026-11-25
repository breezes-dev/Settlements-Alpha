package dev.breezes.settlements.application.ui.dayplan;

import dev.breezes.settlements.application.ui.sync.UiSessionValidator;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import jakarta.inject.Inject;
import lombok.NoArgsConstructor;

import javax.annotation.Nonnull;
import java.util.Optional;

@NoArgsConstructor(onConstructor_ = @Inject)
public final class DayPlanSessionValidator implements UiSessionValidator {

    @Override
    public Optional<String> validate(@Nonnull BaseVillager villager) {
        // TODO: open the screen again once it shows the villager's adopted planning bundle
        return Optional.of("ui.settlements.dayplan.unavailable");
    }

}
