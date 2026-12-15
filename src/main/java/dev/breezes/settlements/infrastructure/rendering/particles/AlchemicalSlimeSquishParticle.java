package dev.breezes.settlements.infrastructure.rendering.particles;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * A small falling bit of an alchemical slime. Each bit shows one randomly chosen quarter-size region of its sprite, so
 * bits spawned together look different from each other.
 */
public class AlchemicalSlimeSquishParticle extends TextureSheetParticle {

    private static final float SPRITE_REGIONS_PER_AXIS = 4.0F;

    // In region widths from the sprite's corner, so each bit shows a quarter-size window at a random spot
    private final float regionOffsetU;
    private final float regionOffsetV;

    private AlchemicalSlimeSquishParticle(ClientLevel level, double x, double y, double z, SpriteSet spriteSet) {
        super(level, x, y, z, 0.0D, 0.0D, 0.0D);
        this.pickSprite(spriteSet);
        this.gravity = 1.0F;
        this.quadSize /= 2.0F;
        this.regionOffsetU = this.random.nextFloat() * (SPRITE_REGIONS_PER_AXIS - 1.0F);
        this.regionOffsetV = this.random.nextFloat() * (SPRITE_REGIONS_PER_AXIS - 1.0F);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    @Override
    protected float getU0() {
        return this.sprite.getU((this.regionOffsetU + 1.0F) / SPRITE_REGIONS_PER_AXIS);
    }

    @Override
    protected float getU1() {
        return this.sprite.getU(this.regionOffsetU / SPRITE_REGIONS_PER_AXIS);
    }

    @Override
    protected float getV0() {
        return this.sprite.getV(this.regionOffsetV / SPRITE_REGIONS_PER_AXIS);
    }

    @Override
    protected float getV1() {
        return this.sprite.getV((this.regionOffsetV + 1.0F) / SPRITE_REGIONS_PER_AXIS);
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
            return new AlchemicalSlimeSquishParticle(level, x, y, z, spriteSet);
        }

    }

}
