#version 150

// The tutorial's hologram over the world: see-through, a touch of the legacy's colour, fine lines of light
// drifting up through it and now and then a brighter band. Colours are premultiplied (the scene's picture is).

uniform sampler2D Sampler0;

uniform float Opacity;
uniform float Time;
uniform vec3 Tint;

in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec4 c = texture(Sampler0, texCoord0);
    // nothing drawn here: no cover and no light (pure light, a glow, has no cover but is kept)
    if (c.a <= 0.002 && max(c.r, max(c.g, c.b)) <= 0.002) {
        discard;
    }
    float y = gl_FragCoord.y;
    // fine lines, a few pixels apart, drifting upward
    float lines = 0.5 + 0.5 * sin(y * 1.3 - Time * 5.0);
    // a soft brighter band climbing slowly through it
    float band = pow(1.0 - abs(fract(y / 240.0 - Time * 0.06) * 2.0 - 1.0), 10.0);
    vec3 rgb = mix(c.rgb, Tint * c.a, 0.12) * (0.86 + 0.14 * lines + 0.35 * band);
    float cover = c.a * (0.5 + 0.1 * lines);
    // more light than cover: it glows a little over what is behind it
    fragColor = vec4(rgb * 0.82, cover) * Opacity;
}
