package dev.breezes.settlements.infrastructure.minecraft.entities.slimes.rendering;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.breezes.settlements.infrastructure.minecraft.entities.slimes.AlchemicalSlime;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.neoforged.neoforge.client.entity.animation.json.AnimationHolder;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * The alchemical slime's rig, animated by the JSON keyframe animations under
 * {@code assets/settlements/neoforge/animations/entity/alchemical_slime}.
 * <p>
 * The model draws one of three selections of a single pose: {@link #setupAnim} leaves the face selected, and
 * {@link #renderCoreOnly} and {@link #renderShellOnly} draw the core or the shell alone. The face is a child of the
 * shell, so it rides the jelly while the core lags inside it.
 */
@ClientSide
public class AlchemicalSlimeModel extends HierarchicalModel<AlchemicalSlime> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocationUtil.mod("alchemical_slime"), "main");

    // The animations address bones by these names
    private static final String SLIME_BONE = "slime";
    private static final String SHELL_BONE = "shell";
    private static final String CORE_BONE = "core";

    // Holders bind to the loaded animation and re-bind on resource reload
    private static final AnimationHolder IDLE_WOBBLE = animationNamed("idle_wobble");
    private static final AnimationHolder IDLE_GLANCE = animationNamed("idle_glance");
    private static final AnimationHolder HOP_LAND = animationNamed("hop_land");
    private static final AnimationHolder BLINK_DEPART = animationNamed("blink_depart");
    private static final AnimationHolder BLINK_ARRIVE = animationNamed("blink_arrive");
    private static final AnimationHolder LOOK_LEFT_EYE_WIDE = animationNamed("look_left_eye_wide");
    private static final AnimationHolder LOOK_RIGHT_EYE_WIDE = animationNamed("look_right_eye_wide");
    private static final AnimationHolder LOOK_GOOGLY_EYES = animationNamed("look_googly_eyes");

    private final ModelPart root;
    private final ModelPart shell;
    private final ModelPart core;
    // Cached because walking the part tree builds a new stream, and these run every frame
    private final List<ModelPart> allParts;

    public AlchemicalSlimeModel(@Nonnull ModelPart root) {
        this.root = root;
        this.shell = root.getChild(SLIME_BONE).getChild(SHELL_BONE);
        this.core = root.getChild(SLIME_BONE).getChild(CORE_BONE);
        this.allParts = root.getAllParts().toList();
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition meshRoot = mesh.getRoot();

        PartDefinition slime = meshRoot.addOrReplaceChild(SLIME_BONE, CubeListBuilder.create(),
                PartPose.offset(0.0F, 24.0F, 0.0F));

        PartDefinition shell = slime.addOrReplaceChild(SHELL_BONE, CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, 0.0F, 0.0F));

        PartDefinition face = shell.addOrReplaceChild("face", CubeListBuilder.create(),
                PartPose.offset(0.0F, -4.0F, -2.5F));
        face.addOrReplaceChild("right_eye", CubeListBuilder.create().texOffs(32, 0)
                        .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-2.25F, -1.0F, 0.0F));
        face.addOrReplaceChild("left_eye", CubeListBuilder.create().texOffs(32, 4)
                        .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(2.25F, -1.0F, 0.0F));
        face.addOrReplaceChild("mouth", CubeListBuilder.create().texOffs(32, 8)
                        .addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.5F, 1.5F, -0.5F));

        slime.addOrReplaceChild(CORE_BONE, CubeListBuilder.create().texOffs(0, 16)
                        .addBox(-2.5F, -2.5F, -2.5F, 5.0F, 5.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, -4.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public ModelPart root() {
        return this.root;
    }

    /**
     * Poses the model from the slime's running animation states and selects the parts the renderer's own pass draws:
     * the face alone.
     */
    @Override
    public void setupAnim(@Nonnull AlchemicalSlime slime, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // Animations add to the pose, so each frame starts from the rest pose
        for (int i = 0; i < this.allParts.size(); i++) {
            this.allParts.get(i).resetPose();
        }

        this.animate(slime.idleWobbleAnimationState, IDLE_WOBBLE, ageInTicks);
        this.animate(slime.idleGlanceAnimationState, IDLE_GLANCE, ageInTicks);
        this.animate(slime.hopLandAnimationState, HOP_LAND, ageInTicks);
        this.animate(slime.blinkDepartAnimationState, BLINK_DEPART, ageInTicks);
        this.animate(slime.blinkArriveAnimationState, BLINK_ARRIVE, ageInTicks);
        this.animate(slime.lookLeftEyeWideAnimationState, LOOK_LEFT_EYE_WIDE, ageInTicks);
        this.animate(slime.lookRightEyeWideAnimationState, LOOK_RIGHT_EYE_WIDE, ageInTicks);
        this.animate(slime.lookGooglyEyesAnimationState, LOOK_GOOGLY_EYES, ageInTicks);

        this.selectFaceOnly();
    }

    /**
     * Draws the core alone, then returns the model to drawing the face alone.
     */
    public void renderCoreOnly(@Nonnull PoseStack poseStack, @Nonnull VertexConsumer buffer, int packedLight,
                               int packedOverlay) {
        this.renderOnly(this.core, poseStack, buffer, packedLight, packedOverlay);
    }

    /**
     * Draws the shell alone, then returns the model to drawing the face alone.
     */
    public void renderShellOnly(@Nonnull PoseStack poseStack, @Nonnull VertexConsumer buffer, int packedLight,
                                int packedOverlay) {
        this.renderOnly(this.shell, poseStack, buffer, packedLight, packedOverlay);
    }

    private void renderOnly(ModelPart part, PoseStack poseStack, VertexConsumer buffer, int packedLight,
                            int packedOverlay) {
        for (int i = 0; i < this.allParts.size(); i++) {
            this.allParts.get(i).skipDraw = true;
        }
        part.skipDraw = false;
        this.renderToBuffer(poseStack, buffer, packedLight, packedOverlay, -1);
        this.selectFaceOnly();
    }

    // Skipping a part skips its own cubes only; its children still draw, so the face's eyes and mouth stay drawn
    private void selectFaceOnly() {
        for (int i = 0; i < this.allParts.size(); i++) {
            this.allParts.get(i).skipDraw = false;
        }
        this.shell.skipDraw = true;
        this.core.skipDraw = true;
    }

    private static AnimationHolder animationNamed(String fileNameWithoutExtension) {
        return getAnimation(ResourceLocationUtil.mod("alchemical_slime/" + fileNameWithoutExtension));
    }

}
