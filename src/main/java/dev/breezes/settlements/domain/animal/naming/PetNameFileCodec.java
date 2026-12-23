package dev.breezes.settlements.domain.animal.naming;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.breezes.settlements.domain.common.TranslatableName;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.function.Function;

/**
 * Datapack codec for a file of pet names. The list of pets must not be empty, the list of everyday names is required
 * but can be, and the list of rare names is optional.
 * <p>
 * A name is either its text or an object with a translation key and the text to fall back on. The text must not be
 * blank.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PetNameFileCodec {

    private static final Codec<String> TEXT_CODEC = Codec.string(1, TranslatableName.MAX_LENGTH)
            .validate(text -> text.isBlank()
                    ? DataResult.error(() -> "A pet name must not be blank")
                    : DataResult.success(text));

    private static final Codec<TranslatableName> TRANSLATED_NAME_CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    Codec.string(1, TranslatableName.MAX_LENGTH).fieldOf("translate")
                            .forGetter(TranslatableName::translationKey),
                    TEXT_CODEC.fieldOf("fallback").forGetter(TranslatableName::text)
            ).apply(instance, (translationKey, text) -> TranslatableName.builder()
                    .text(text)
                    .translationKey(translationKey)
                    .build()));

    private static final Codec<TranslatableName> NAME_CODEC = Codec.either(TEXT_CODEC, TRANSLATED_NAME_CODEC)
            .xmap(name -> name.map(TranslatableName::untranslated, Function.identity()),
                    name -> name.translationKey() == null ? Either.left(name.text()) : Either.right(name));

    public static final Codec<PetNameFile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.listOf(1, Integer.MAX_VALUE).fieldOf("pets").forGetter(PetNameFile::petTypeIds),
            NAME_CODEC.listOf().fieldOf("names").forGetter(file -> file.names().everydayNames()),
            NAME_CODEC.listOf().optionalFieldOf("rare_names", List.of()).forGetter(file -> file.names().rareNames())
    ).apply(instance, (petTypeIds, everydayNames, rareNames) -> new PetNameFile(petTypeIds, PetNamePool.builder()
            .everydayNames(everydayNames)
            .rareNames(rareNames)
            .build())));

}
