package dev.breezes.settlements.presentation.ui.book;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.breezes.settlements.shared.annotations.functional.ClientSide;
import dev.breezes.settlements.shared.util.ResourceLocationUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Registration and storage for the book page shader that reduces saturation and brightness. The shader uses the
 * POSITION_TEX_COLOR vertex format.
 */
@ClientSide
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DesaturatedBookPageShader {

    private static final ResourceLocation LOCATION = ResourceLocationUtil.mod("book_page_desaturated");

    /**
     * Fraction of the original RGB mixed with grayscale before dimming.
     */
    private static final float SATURATION = 0.0F;

    /**
     * RGB multiplier applied after desaturation.
     */
    private static final float BRIGHTNESS = 0.97F;

    /**
     * Null until the first shader is installed.
     */
    @Nullable
    private static ShaderInstance loadedShader;

    /**
     * Registers the page shader for installation during a resource reload.
     *
     * @throws UncheckedIOException if loading the shader throws an IOException
     */
    public static void register(@Nonnull RegisterShadersEvent event) {
        ShaderInstance shader;
        try {
            shader = new ShaderInstance(event.getResourceProvider(), LOCATION, DefaultVertexFormat.POSITION_TEX_COLOR);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not load the shader " + LOCATION, exception);
        }
        event.registerShader(shader, DesaturatedBookPageShader::keepLoaded);
    }

    /**
     * The current desaturation shader.
     *
     * @throws IllegalStateException if no shader has been installed
     */
    static ShaderInstance getShader() {
        if (loadedShader == null) {
            throw new IllegalStateException("The desaturated book page shader is not loaded");
        }
        return loadedShader;
    }

    private static void keepLoaded(@Nonnull ShaderInstance shader) {
        // Set both uniforms on every shader instance because uniform values are local to that instance
        shader.safeGetUniform("Saturation").set(SATURATION);
        shader.safeGetUniform("Brightness").set(BRIGHTNESS);
        loadedShader = shader;
    }

}
