#version 150

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float Saturation;
uniform float Brightness;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

// The luma weights of CSS's saturate filter
const vec3 LUMA_WEIGHTS = vec3(0.213, 0.715, 0.072);

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    // Match the vanilla position-texture-color alpha cutoff to preserve page coverage during desaturation
    if (color.a < 0.1) {
        discard;
    }
    float luma = dot(color.rgb, LUMA_WEIGHTS);
    color.rgb = mix(vec3(luma), color.rgb, Saturation) * Brightness;
    fragColor = color * ColorModulator;
}
