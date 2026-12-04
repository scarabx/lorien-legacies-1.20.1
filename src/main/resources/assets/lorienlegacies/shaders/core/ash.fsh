#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;   // the mob's own skin: its shape (alpha) and colours
uniform sampler2D Sampler3;   // ash_skin.png: charred ash, cracked into plates
uniform sampler2D Sampler4;   // ash_embers.png: the glowing cracks
uniform sampler2D Sampler5;   // molten.png: flowing molten iron

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 shade;
in vec4 params;
in vec4 lightMapColor;
in vec2 texCoord0;

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

// black body: dull red, orange, yellow, nearly white (the same ramp as the fire textures)
vec3 fire(float t) {
    t = clamp(t, 0.0, 1.0);
    vec3 c = mix(vec3(0.30, 0.02, 0.0), vec3(0.78, 0.12, 0.01), smoothstep(0.12, 0.30, t));
    c = mix(c, vec3(1.0, 0.38, 0.04), smoothstep(0.30, 0.50, t));
    c = mix(c, vec3(1.0, 0.62, 0.14), smoothstep(0.50, 0.68, t));
    c = mix(c, vec3(1.0, 0.84, 0.42), smoothstep(0.68, 0.84, t));
    c = mix(c, vec3(1.0, 0.97, 0.84), smoothstep(0.84, 1.0, t));
    return c * smoothstep(0.0, 0.12, t);
}

void main() {
    vec4 skin = texture(Sampler0, texCoord0);
    if (skin.a < 0.1) {
        discard;
    }
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 texel = floor(texCoord0 * size);
    vec2 fine = texCoord0 * size / 32.0;          // two ash pixels to every pixel of the mob's skin
    vec3 light = (lightMapColor * shade).rgb;
    vec3 colour;

    if (params.b < 0.5) {
        // Ash: each pixel chars at its own moment, so black spreads over the body in patches, a glowing
        // edge running ahead of it; then cracked ash with the last heat glowing in the cracks.
        float burn = params.r;
        float heat = params.g;
        float when = noise(texel * 0.21 + 3.7) * 0.7 + hash(texel) * 0.3;
        float charred = smoothstep(when, when + 0.16, burn * 1.2);
        float edge = charred * (1.0 - charred) * 4.0;
        vec3 scorched = skin.rgb * mix(vec3(1.0), vec3(0.55, 0.40, 0.32), clamp(burn * 1.6, 0.0, 1.0));
        vec3 ash = texture(Sampler3, fine).rgb;
        vec3 cracks = texture(Sampler4, fine).rgb;
        colour = mix(scorched, ash, charred) * light
                + fire(0.62 + 0.2 * hash(texel + 9.0)) * edge * 1.3
                + cracks * charred * heat;
    } else {
        // Molten iron: the golem's own iron reddens as the heat reaches it, then runs as glowing metal.
        float heat = params.r;
        vec2 flow = fine + vec2(0.0, params.a);
        vec3 molten = texture(Sampler5, flow).rgb;
        float runny = smoothstep(0.35, 0.8, heat);
        vec3 iron = skin.rgb * light;
        vec3 redHot = iron * 0.5 + fire(heat * 0.62 + 0.08 * noise(texel * 0.5)) * smoothstep(0.02, 0.4, heat);
        colour = mix(redHot, molten * (0.75 + 0.35 * heat), runny);
    }
    fragColor = linear_fog(vec4(colour, 1.0) * ColorModulator, vertexDistance, FogStart, FogEnd, FogColor);
}
