package dev.breezes.settlements.presentation.ui.book;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.Getter;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.Validate;
import org.joml.Vector3f;

import javax.annotation.Nonnull;
import java.util.NoSuchElementException;
import java.util.function.DoubleBinaryOperator;
import java.util.function.ToDoubleFunction;

/**
 * The villager book's binding: its boards, spine, strap, and clasp, authored in entity-model space with x mirrored and
 * y pointing down. The pages' paper is not part of it.
 */
@ClientSide
public final class VillagerBookBindingModel {

    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocationUtil.mod("villager_book_binding"), "main");

    /**
     * The binding's pixel art, drawn with nearest filtering and no mip levels.
     */
    static final ResourceLocation TEXTURE = ResourceLocationUtil.mod("textures/gui/book/binding.png");

    /**
     * The height entity-model space runs y down from, in model units.
     */
    private static final float MODEL_SPACE_ORIGIN_Y = 24.0F;

    /**
     * How many model units a ModelPart's unit spans: parts draw in sixteenths of a model unit.
     */
    private static final float MODEL_UNITS_PER_PART_UNIT = 16.0F;

    private final ModelPart root;
    private final ModelPart backCover;
    private final ModelPart spine;
    private final ModelPart frontCover;
    private final ModelPart strap;
    private final ModelPart clasp;

    /**
     * Entity-model space to the book's frame, set again before each bake.
     */
    private final PoseStack modelToBook = new PoseStack();

    /**
     * Where the bones turn and the boards end, read from the layer.
     */
    @Getter
    private final BookBindingGeometry geometry;

    /**
     * @param root the baked root of {@link #LAYER}
     * @throws NoSuchElementException if the layer lacks one of the binding's bones
     */
    VillagerBookBindingModel(@Nonnull ModelPart root) {
        this.root = root;
        ModelPart book = root.getChild("book");
        this.backCover = book.getChild("back_cover");
        this.spine = book.getChild("spine");
        this.frontCover = this.spine.getChild("front_cover");
        this.strap = this.frontCover.getChild("strap");
        this.clasp = this.strap.getChild("clasp");

        // A bone's offset is its pivot relative to its parent's, so each pivot sums the offsets down from the book
        // bone, whose parent is the layer's unmoved root
        Vector3f backCoverPivot = toBookFrame(book.x + this.backCover.x, book.y + this.backCover.y,
                book.z + this.backCover.z);
        Vector3f spinePivot = toBookFrame(book.x + this.spine.x, book.y + this.spine.y, book.z + this.spine.z);
        Vector3f frontCoverPivot = toBookFrame(book.x + this.spine.x + this.frontCover.x,
                book.y + this.spine.y + this.frontCover.y, book.z + this.spine.z + this.frontCover.z);
        // Model space mirrors x and runs y down, so the board's least model x and y are the book's greatest
        float backBoardForeEdgeX = backCoverPivot.x - leastOfOwnCubes(this.backCover, cube -> cube.minX);
        float boardHeadEdgeY = backCoverPivot.y - leastOfOwnCubes(this.backCover, cube -> cube.minY);
        float spineTailEdgeY = spinePivot.y - greatestOfOwnCubes(this.spine, cube -> cube.maxY);
        float spineOuterFaceZ = spinePivot.z + leastOfOwnCubes(this.spine, cube -> cube.minZ);
        float frontBoardOuterFaceZ = frontCoverPivot.z + leastOfOwnCubes(this.frontCover, cube -> cube.minZ);
        // The strap and clasp lie along the front board's x axis when open, their bones offset from it and from each
        // other. Model x grows away from the book's, so the strap's least x is its root
        float strapRootModelX = this.strap.x + leastOfOwnCubes(this.strap, cube -> cube.minX);
        float claspTipModelX = this.strap.x + this.clasp.x + greatestOfOwnCubes(this.clasp, cube -> cube.maxX);
        float claspHalfHeight = greatestOfOwnCubes(this.clasp, cube -> cube.maxY);
        this.geometry = BookBindingGeometry.builder()
                .bookPivot(toBookFrame(book.x, book.y, book.z))
                .backCoverPivot(backCoverPivot)
                .spinePivot(spinePivot)
                .frontCoverPivot(frontCoverPivot)
                .backBoardForeEdgeX(backBoardForeEdgeX)
                .boardHeadEdgeY(boardHeadEdgeY)
                .spineTailEdgeY(spineTailEdgeY)
                .spineOuterFaceZ(spineOuterFaceZ)
                .frontBoardOuterFaceZ(frontBoardOuterFaceZ)
                .openStrapRootX(frontCoverPivot.x - strapRootModelX)
                .openClaspTipX(frontCoverPivot.x - claspTipModelX)
                .openClaspCenterY(frontCoverPivot.y - this.strap.y)
                .openClaspHalfHeight(claspHalfHeight)
                .openStrapZ(frontCoverPivot.z + this.strap.z)
                .build();
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition book = root.addOrReplaceChild("book", CubeListBuilder.create(),
                PartPose.offset(0.0F, -82.0F, 0.0F));

        book.addOrReplaceChild("back_cover", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-166.0F, -106.0F, -2.0F, 166.0F, 212.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-6.0F, 0.0F, -6.0F));

        PartDefinition spine = book.addOrReplaceChild("spine", CubeListBuilder.create()
                        .texOffs(672, 0).addBox(0.0F, -106.0F, -2.0F, 12.0F, 212.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-6.0F, 0.0F, -6.0F));

        PartDefinition frontCover = spine.addOrReplaceChild("front_cover", CubeListBuilder.create()
                        .texOffs(336, 0).addBox(0.0F, -106.0F, -2.0F, 166.0F, 212.0F, 2.0F, new CubeDeformation(0.0F)),
                PartPose.offset(12.0F, 0.0F, 0.0F));

        frontCover.addOrReplaceChild("clasp_mount", CubeListBuilder.create()
                        .texOffs(700, 0).addBox(-2.0F, -6.0F, -1.0F, 27.0F, 12.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(700, 16).addBox(-6.0F, -8.0F, -1.5F, 12.0F, 16.0F, 1.5F, new CubeDeformation(0.0F))
                        .texOffs(730, 16).addBox(-8.0F, -6.0F, -1.5F, 2.0F, 12.0F, 1.5F, new CubeDeformation(0.0F))
                        .texOffs(740, 16).addBox(-10.0F, -4.0F, -1.5F, 2.0F, 8.0F, 1.5F, new CubeDeformation(0.0F))
                        .texOffs(750, 16).addBox(-12.0F, -2.0F, -1.5F, 2.0F, 4.0F, 1.5F, new CubeDeformation(0.0F)),
                PartPose.offset(141.0F, 0.0F, -2.0F));

        PartDefinition strap = frontCover.addOrReplaceChild("strap", CubeListBuilder.create()
                        .texOffs(782, 0).addBox(-0.5F, -6.0F, -0.5F, 18.0F, 12.0F, 1.0F, new CubeDeformation(0.0F)),
                PartPose.offset(166.5F, 0.0F, -2.5F));

        strap.addOrReplaceChild("clasp", CubeListBuilder.create()
                        .texOffs(821, 0).addBox(0.5F, -6.0F, -0.5F, 8.0F, 12.0F, 1.0F, new CubeDeformation(0.0F))
                        .texOffs(760, 16).addBox(8.5F, -8.0F, -1.0F, 12.0F, 16.0F, 1.5F, new CubeDeformation(0.0F))
                        .texOffs(790, 16).addBox(20.5F, -6.0F, -1.0F, 2.0F, 12.0F, 1.5F, new CubeDeformation(0.0F))
                        .texOffs(800, 16).addBox(22.5F, -4.0F, -1.0F, 2.0F, 8.0F, 1.5F, new CubeDeformation(0.0F))
                        .texOffs(810, 16).addBox(24.5F, -2.0F, -1.0F, 2.0F, 4.0F, 1.5F, new CubeDeformation(0.0F)),
                PartPose.offset(17.0F, 0.0F, 0.0F));

        return LayerDefinition.create(mesh, 1024, 432);
    }

    /**
     * Poses the binding by the pose's openness and clasp undone, then writes its quads to the consumer in the book's
     * frame, lit at full brightness with no overlay, in the vertex format of an entity model. Whatever an earlier call
     * posed is replaced. It allocates nothing of its own.
     */
    void bakeAt(@Nonnull BookPose pose, @Nonnull VertexConsumer consumer) {
        // The book bone stays unturned: its pitch is the book-to-scene frame, so a baked binding survives a tilt
        this.backCover.yRot = toModelYaw(pose.backCoverYawDegrees());
        this.spine.yRot = toModelYaw(pose.spineYawDegrees());
        this.frontCover.yRot = toModelYaw(pose.frontCoverYawDegrees());
        this.strap.yRot = toModelYaw(pose.strapYawDegrees());
        this.clasp.yRot = toModelYaw(pose.claspYawDegrees());

        this.modelToBook.setIdentity();
        // Two negated axes are a half turn about z, so the faces keep their winding
        this.modelToBook.translate(0.0F, MODEL_SPACE_ORIGIN_Y, 0.0F);
        this.modelToBook.scale(-MODEL_UNITS_PER_PART_UNIT, -MODEL_UNITS_PER_PART_UNIT, MODEL_UNITS_PER_PART_UNIT);
        this.root.render(this.modelToBook, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }

    /**
     * A point in entity-model space, in model units, in the book's frame.
     */
    private static Vector3f toBookFrame(float modelX, float modelY, float modelZ) {
        return new Vector3f(-modelX, MODEL_SPACE_ORIGIN_Y - modelY, modelZ);
    }

    /**
     * A yaw in the book's frame as a ModelPart's y rotation, in radians. Model space negates x and y, which reverses
     * every turn about y.
     */
    private static float toModelYaw(float bookYawDegrees) {
        return (float) -Math.toRadians(bookYawDegrees);
    }

    /**
     * The least value of a coordinate over the part's own cubes, leaving out its children's, in the part's model units.
     *
     * @throws IllegalStateException if the part has no cubes of its own
     */
    private static float leastOfOwnCubes(@Nonnull ModelPart part, @Nonnull ToDoubleFunction<ModelPart.Cube> coordinate) {
        return (float) combineOwnCubeCoordinates(part, coordinate, Double.POSITIVE_INFINITY, Math::min);
    }

    /**
     * The greatest value of a coordinate over the part's own cubes, leaving out its children's, in the part's model
     * units.
     *
     * @throws IllegalStateException if the part has no cubes of its own
     */
    private static float greatestOfOwnCubes(@Nonnull ModelPart part,
                                            @Nonnull ToDoubleFunction<ModelPart.Cube> coordinate) {
        return (float) combineOwnCubeCoordinates(part, coordinate, Double.NEGATIVE_INFINITY, Math::max);
    }

    private static double combineOwnCubeCoordinates(@Nonnull ModelPart part,
                                                    @Nonnull ToDoubleFunction<ModelPart.Cube> coordinate,
                                                    double startingValue,
                                                    @Nonnull DoubleBinaryOperator combiner) {
        double[] combined = {startingValue};
        part.visit(new PoseStack(), (pose, path, index, cube) -> {
            // The part's own cubes are visited at the empty path, its descendants' at theirs
            if (path.isEmpty()) {
                combined[0] = combiner.applyAsDouble(combined[0], coordinate.applyAsDouble(cube));
            }
        });
        Validate.validState(combined[0] != startingValue, "The binding's part has no cubes");
        return combined[0];
    }

}
