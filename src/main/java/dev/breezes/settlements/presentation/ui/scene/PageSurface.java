package dev.breezes.settlements.presentation.ui.scene;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import net.minecraft.client.Minecraft;
import org.apache.commons.lang3.Validate;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;

/**
 * A GUI surface texture with a depth buffer. The texture is sampled linearly through a mip chain and clamped at
 * its edges.
 * <p>
 * The texture exists from its first build until release, on the render thread. Each build leaves its contents
 * undefined until drawn.
 */
@ClientSide
public final class PageSurface {

    private final int pageWidth;
    private final int pageHeight;

    @Nullable
    private RenderTarget target;
    private int builtForTexelsPerGuiPixel;

    /**
     * @param pageWidth  the page's width in GUI px
     * @param pageHeight the page's height in GUI px
     */
    public PageSurface(int pageWidth, int pageHeight) {
        Validate.isTrue(pageWidth > 0 && pageHeight > 0, "Page size must be positive, got %dx%d", pageWidth, pageHeight);
        this.pageWidth = pageWidth;
        this.pageHeight = pageHeight;
    }

    /**
     * Builds the texture if missing or built at a different density. A build leaves the main target bound for writing
     * with its viewport.
     *
     * @param texelsPerGuiPixel the positive number of texels per GUI pixel along each axis
     * @return whether the texture was built, leaving its contents to be drawn
     */
    public boolean ensureBuiltForTexelsPerGuiPixel(int texelsPerGuiPixel) {
        if (this.target != null && this.builtForTexelsPerGuiPixel == texelsPerGuiPixel) {
            return false;
        }

        int deviceWidth = this.pageWidth * texelsPerGuiPixel;
        int deviceHeight = this.pageHeight * texelsPerGuiPixel;
        if (this.target == null) {
            this.target = new TextureTarget(deviceWidth, deviceHeight, true, Minecraft.ON_OSX);
        } else {
            this.target.resize(deviceWidth, deviceHeight, Minecraft.ON_OSX);
        }
        this.builtForTexelsPerGuiPixel = texelsPerGuiPixel;

        // Every allocation resets the color texture's filter to nearest, for minification and magnification alike
        GlStateManager._bindTexture(this.target.getColorTextureId());
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._bindTexture(0);
        // Allocation provides only level 0, and a mipmapped filter samples an incomplete texture as black
        this.regenerateMipmaps();

        // Allocation leaves the default framebuffer bound, with this texture's viewport
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        return true;
    }

    /**
     * The texture's render target, sized for the current texel density.
     *
     * @throws IllegalStateException if the texture is not built
     */
    public RenderTarget getTarget() {
        // A plain branch, since the texture is drawn with every frame and Validate would allocate its arguments
        if (this.target == null) {
            throw new IllegalStateException("Page surface is not built");
        }
        return this.target;
    }

    /**
     * Rebuilds the mip chain from the texture's full-resolution level. Call it after every draw into the texture.
     *
     * @throws IllegalStateException if the texture is not built
     */
    public void regenerateMipmaps() {
        GlStateManager._bindTexture(this.getTarget().getColorTextureId());
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GlStateManager._bindTexture(0);
    }

    /**
     * Frees the texture, if built. The next build allocates it again. Leaves the main target bound for writing, with
     * its viewport.
     */
    public void release() {
        if (this.target == null) {
            return;
        }

        this.target.destroyBuffers();
        this.target = null;
        // Freeing leaves the default framebuffer bound
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

}
