package dev.breezes.settlements.infrastructure.minecraft.entities.slimes.rendering;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.animation.AnimationDefinition;
import net.neoforged.neoforge.client.entity.animation.json.AnimationParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlchemicalSlimeAnimationFilesTest {

    private static final String ANIMATION_DIRECTORY = "/assets/settlements/neoforge/animations/entity/alchemical_slime";

    @Test
    void everyAnimationFile_decodesAndAnimatesOnlyBonesTheModelHas() throws IOException, URISyntaxException {
        AlchemicalSlimeModel model = new AlchemicalSlimeModel(AlchemicalSlimeModel.createBodyLayer().bakeRoot());
        List<Path> animationFiles = listAnimationFiles();
        assertFalse(animationFiles.isEmpty(), "no animation files found under " + ANIMATION_DIRECTORY);

        for (Path animationFile : animationFiles) {
            AnimationDefinition animation = decode(animationFile);
            for (String bone : animation.boneAnimations().keySet()) {
                assertTrue(model.getAnyDescendantWithName(bone).isPresent(),
                        animationFile.getFileName() + " animates bone '" + bone + "', which the model does not have");
            }
        }
    }

    private static List<Path> listAnimationFiles() throws IOException, URISyntaxException {
        Path directory = Paths.get(AlchemicalSlimeAnimationFilesTest.class.getResource(ANIMATION_DIRECTORY).toURI());
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(file -> file.getFileName().toString().endsWith(".json")).sorted().toList();
        }
    }

    private static AnimationDefinition decode(Path animationFile) throws IOException {
        try (Reader reader = Files.newBufferedReader(animationFile)) {
            return AnimationParser.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                    .getOrThrow(message -> new AssertionError(animationFile.getFileName() + " does not decode: " + message));
        }
    }

}
