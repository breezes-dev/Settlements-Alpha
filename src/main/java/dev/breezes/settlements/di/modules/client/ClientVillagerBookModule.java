package dev.breezes.settlements.di.modules.client;

import dagger.Binds;
import dagger.Module;
import dagger.multibindings.IntoSet;
import dev.breezes.settlements.infrastructure.rendering.highlight.EntityHighlightProvider;
import dev.breezes.settlements.infrastructure.rendering.highlight.FoundPetHighlightProvider;

@Module
public abstract class ClientVillagerBookModule {

    @Binds
    @IntoSet
    abstract EntityHighlightProvider foundPetHighlightProvider(FoundPetHighlightProvider implementation);

}
