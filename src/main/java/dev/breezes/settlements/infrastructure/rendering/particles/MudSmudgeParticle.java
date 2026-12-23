package dev.breezes.settlements.infrastructure.rendering.particles;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.shared.util.RandomUtil;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A see-through smudge of mud that lies flat on the ground and fades out toward the end of its life.
 */
public class MudSmudgeParticle extends TextureSheetParticle {

    private static final ClockTicks MIN_LIFETIME = ClockTicks.seconds(10);
    private static final ClockTicks MAX_EXTRA_LIFETIME = ClockTicks.seconds(5);
    private static final float OPACITY = 0.65F;
    // Fraction of the lifetime over which the smudge keeps its full opacity
    private static final float FADE_START = 0.6F;
    private static final double PIXELS_PER_BLOCK = 16.0D;

    private final Quaternionf orientation;

    private MudSmudgeParticle(ClientLevel level, double x, double y, double z, float scale, SpriteSet spriteSet) {
        // Lined up with the block's own pixels, the smudge looks like part of the ground, and the small random height
        // keeps overlapping smudges from flickering
        super(level,
                Math.round(x * PIXELS_PER_BLOCK) / PIXELS_PER_BLOCK,
                y + 0.005D + RandomUtil.RANDOM.nextDouble() * 0.01D,
                Math.round(z * PIXELS_PER_BLOCK) / PIXELS_PER_BLOCK);

        this.lifetime = MIN_LIFETIME.getTicksAsInt() + this.random.nextInt(MAX_EXTRA_LIFETIME.getTicksAsInt());
        this.hasPhysics = false;

        this.pickSprite(spriteSet);
        // Half the width of the sprite's four pixels
        this.quadSize = (float) (2.0D / PIXELS_PER_BLOCK) * scale;
        this.alpha = OPACITY;

        // Quarter turns vary the smudges without tilting their pixels against the block's
        this.orientation = new Quaternionf()
                .rotationY(this.random.nextInt(4) * Mth.HALF_PI)
                .rotateX(-Mth.HALF_PI);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void render(@Nonnull VertexConsumer buffer, @Nonnull Camera camera, float partialTicks) {
        float progress = (this.age + partialTicks) / this.lifetime;
        this.alpha = OPACITY * Mth.clamp((1.0F - progress) / (1.0F - FADE_START), 0.0F, 1.0F);
        this.renderRotatedQuad(buffer, camera, this.orientation, partialTicks);
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {

        private final SpriteSet spriteSet;

        public Provider(SpriteSet spriteSet) {
            this.spriteSet = spriteSet;
        }

        @Override
        @Nullable
        public Particle createParticle(@Nonnull SimpleParticleType type,
                                       @Nonnull ClientLevel level,
                                       double x, double y, double z,
                                       double dx, double dy, double dz) {
            return new MudSmudgeParticle(level, x, y, z, (float) dx, spriteSet);
        }

    }

}
