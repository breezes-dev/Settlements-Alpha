package dev.breezes.settlements.infrastructure.minecraft.entities.golems.rendering;

import dev.breezes.settlements.infrastructure.minecraft.entities.golems.Tuffie;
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
 * The tuffie's rig, animated by the JSON keyframe animations under
 * assets/settlements/neoforge/animations/entity/tuffie. {@link #setupAnim} is the one place that poses it.
 */
@ClientSide
public class TuffieModel extends HierarchicalModel<Tuffie> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocationUtil.mod("tuffie"), "main");

    // The clip's short stride can't keep pace with the tuffie's ground speed without flickering the legs, so the walk
    // plays at a steady waddle cadence and the feet slide
    private static final float WALK_ANIMATION_SPEED = 7.5F;
    // High enough that the walk reaches full weight below the tuffie's cruising limb swing, so the full waddle plays
    // while it walks and a modest speed retune doesn't shrink it
    private static final float WALK_ANIMATION_SCALE = 6.0F;

    // Keep the holders so a resource reload can replace the clips without rebuilding the model
    private static final AnimationHolder IDLE = animationNamed("idle");
    private static final AnimationHolder IDLE_LOOK = animationNamed("idle_look");
    private static final AnimationHolder WALK = animationNamed("walk");
    private static final AnimationHolder BURROW_DIG = animationNamed("burrow_dig");
    private static final AnimationHolder BURROW_EMERGE = animationNamed("burrow_emerge");
    private static final AnimationHolder FOLD_TO_BLOCK = animationNamed("fold_to_block");
    private static final AnimationHolder BLOCK_FORM = animationNamed("block_form");
    private static final AnimationHolder UNFOLD_FROM_BLOCK = animationNamed("unfold_from_block");
    private static final AnimationHolder ATTACK_HEADBUTT = animationNamed("attack_headbutt");
    private static final AnimationHolder TOPPLE_FALL = animationNamed("topple_fall");
    private static final AnimationHolder TOPPLE_STRUGGLE = animationNamed("topple_struggle");
    private static final AnimationHolder TOPPLE_GETUP = animationNamed("topple_getup");
    private static final AnimationHolder AWAKEN = animationNamed("awaken");

    private final ModelPart root;
    // Cached because walking the part tree builds a new stream, and this runs every frame
    private final List<ModelPart> allParts;

    public TuffieModel(@Nonnull ModelPart meshRoot) {
        // Clips resolve their "root" bone to root(), so it must be that bone, which pivots at the feet, and not the
        // mesh root above it, which pivots over the head
        this.root = meshRoot.getChild("root");
        this.allParts = this.root.getAllParts().toList();
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition meshRoot = mesh.getRoot();

        PartDefinition root = meshRoot.addOrReplaceChild("root", CubeListBuilder.create(),
                PartPose.offset(0.0F, 24.0F, 0.0F));

        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-8.0F, -16.0F, -8.0F, 16.0F, 16.0F, 16.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, -4.0F, 0.0F));

        body.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(0, 32)
                        .addBox(-3.0F, -1.0F, -2.0F, 3.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-8.0F, -7.0F, -2.0F));
        body.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(14, 32)
                        .addBox(0.0F, -1.0F, -2.0F, 3.0F, 6.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(8.0F, -7.0F, -2.0F));

        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(28, 32)
                        .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-4.0F, -4.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(44, 32)
                        .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(0.0F)),
                PartPose.offset(4.0F, -4.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return this.root;
    }

    @Override
    public void setupAnim(@Nonnull Tuffie tuffie, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        // Animations add to the pose, so each frame starts from the rest pose
        for (int i = 0; i < this.allParts.size(); i++) {
            this.allParts.get(i).resetPose();
        }

        // Residual limb swing would add a waddle to body animations and to the stationary headbutt
        if (tuffie.getBodyState().allowsMovement() && !tuffie.isHeadbuttPlaying()) {
            this.animateWalk(WALK, limbSwing, limbSwingAmount, WALK_ANIMATION_SPEED, WALK_ANIMATION_SCALE);
        }
        this.animate(tuffie.idleAnimationState, IDLE, ageInTicks);
        this.animate(tuffie.idleLookAnimationState, IDLE_LOOK, ageInTicks);
        this.animate(tuffie.burrowDigAnimationState, BURROW_DIG, ageInTicks);
        this.animate(tuffie.burrowEmergeAnimationState, BURROW_EMERGE, ageInTicks);
        this.animate(tuffie.foldToBlockAnimationState, FOLD_TO_BLOCK, ageInTicks);
        this.animate(tuffie.blockFormAnimationState, BLOCK_FORM, ageInTicks);
        this.animate(tuffie.unfoldFromBlockAnimationState, UNFOLD_FROM_BLOCK, ageInTicks);
        this.animate(tuffie.attackHeadbuttAnimationState, ATTACK_HEADBUTT, ageInTicks);
        this.animate(tuffie.toppleFallAnimationState, TOPPLE_FALL, ageInTicks);
        this.animate(tuffie.toppleStruggleAnimationState, TOPPLE_STRUGGLE, ageInTicks);
        this.animate(tuffie.toppleGetupAnimationState, TOPPLE_GETUP, ageInTicks);
        this.animate(tuffie.awakenAnimationState, AWAKEN, ageInTicks);
    }

    private static AnimationHolder animationNamed(String fileNameWithoutExtension) {
        return getAnimation(ResourceLocationUtil.mod("tuffie/" + fileNameWithoutExtension));
    }

}
