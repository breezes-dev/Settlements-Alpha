package dev.breezes.settlements.infrastructure.minecraft.entities;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.breezes.settlements.infrastructure.minecraft.entities.golems.rendering.TuffieModel;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.rendering.AlchemicalSlimeModel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.neoforged.neoforge.client.entity.animation.json.AnimationParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the JSON clips of every animated model against the bones they animate. The animation folders are discovered, so
 * a folder with no model registered here fails the test, and so does a registered model whose folder is gone.
 */
class JsonAnimatedModelAnimationFilesTest {

    private static final String ANIMATIONS_DIRECTORY = "/assets/settlements/neoforge/animations/entity";

    private static final Map<String, AnimatedModel> MODELS_BY_ANIMATION_FOLDER = Map.of(
            "alchemical_slime", new AnimatedModel(AlchemicalSlimeModel::createBodyLayer, AlchemicalSlimeModel::new),
            "tuffie", new AnimatedModel(TuffieModel::createBodyLayer, TuffieModel::new));

    @Test
    void animationFolders_matchTheRegisteredModels() throws IOException, URISyntaxException {
        // Act
        Set<String> folderNames = listAnimationFolders().stream()
                .map(folder -> folder.getFileName().toString())
                .collect(Collectors.toSet());

        // Assert
        assertEquals(MODELS_BY_ANIMATION_FOLDER.keySet(), folderNames);
    }

    @Test
    void rootBone_whenTheMeshHasOne_isThePartItsClipsMove() {
        MODELS_BY_ANIMATION_FOLDER.forEach((folderName, animatedModel) -> {
            // Arrange
            ModelPart meshRoot = animatedModel.layer().get().bakeRoot();
            if (!meshRoot.hasChild("root")) {
                return;
            }

            // Act
            ModelPart animatedRoot = animatedModel.constructor().apply(meshRoot)
                    .getAnyDescendantWithName("root")
                    .orElseThrow();

            // Assert
            assertSame(meshRoot.getChild("root"), animatedRoot,
                    folderName + " animates the mesh root, whose pivot is not the one its clips were made around");
        });
    }

    @Test
    void everyAnimationFile_decodesAndAnimatesOnlyBonesItsModelHas() throws IOException, URISyntaxException {
        for (Path animationFolder : listAnimationFolders()) {
            // Arrange
            String folderName = animationFolder.getFileName().toString();
            AnimatedModel animatedModel = MODELS_BY_ANIMATION_FOLDER.get(folderName);
            if (animatedModel == null) {
                continue;
            }

            HierarchicalModel<?> model = animatedModel.constructor().apply(animatedModel.layer().get().bakeRoot());
            List<Path> animationFiles = listAnimationFiles(animationFolder);
            assertFalse(animationFiles.isEmpty(), "no animation files found in " + folderName);

            for (Path animationFile : animationFiles) {
                // Act
                AnimationDefinition animation = decode(animationFile);
                // Assert
                for (String bone : animation.boneAnimations().keySet()) {
                    assertTrue(model.getAnyDescendantWithName(bone).isPresent(),
                            folderName + "/" + animationFile.getFileName() + " animates bone '" + bone
                                    + "', which the model does not have");
                }
            }
        }
    }

    private static List<Path> listAnimationFolders() throws IOException, URISyntaxException {
        Path directory = Paths.get(JsonAnimatedModelAnimationFilesTest.class.getResource(ANIMATIONS_DIRECTORY).toURI());
        try (Stream<Path> children = Files.list(directory)) {
            return children.filter(Files::isDirectory).sorted().toList();
        }
    }

    private static List<Path> listAnimationFiles(Path animationFolder) throws IOException {
        try (Stream<Path> files = Files.list(animationFolder)) {
            return files.filter(file -> file.getFileName().toString().endsWith(".json")).sorted().toList();
        }
    }

    private static AnimationDefinition decode(Path animationFile) throws IOException {
        try (Reader reader = Files.newBufferedReader(animationFile)) {
            return AnimationParser.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                    .getOrThrow(message -> new AssertionError(animationFile.getFileName() + " does not decode: " + message));
        }
    }

    private record AnimatedModel(Supplier<LayerDefinition> layer,
                                 Function<ModelPart, HierarchicalModel<?>> constructor) {
    }

}
