#version 150

// Heat haze: the view behind, read a little off its own place, the offset rippling finely as warm air does (fine
// ripples make straight lines waver; a broad, smooth offset would only shift the picture, which the eye does not see).
// Colour says what is drawn: red 0 a beam (u along it, from the hand to the held thing; v across it; blue its length,
// 32 blocks is 1), red 1 a round shimmer (u, v over the disk); green 1 makes the round one a ripple, blue its age
// (0 to 1). Alpha is how strong.

uniform sampler2D Sampler0;
uniform float GameTime;

in vec4 vertexColor;
in vec2 texCoord0;
in vec4 clipPos;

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

// two layers of wandering, the second finer and quicker, -0.5 to 0.5 each way
vec2 wander(vec2 p, float t) {
    vec2 a = vec2(noise(p + vec2(0.0, t)), noise(p + vec2(17.3, -t * 0.9))) - 0.5;
    vec2 b = vec2(noise(p * 2.3 + vec2(5.1, t * 1.7)), noise(p * 2.3 + vec2(-9.7, -t * 1.4))) - 0.5;
    return a * 0.7 + b * 0.3;
}

void main() {
    float t = GameTime * 1200.0; // seconds
    vec2 uv = texCoord0;
    float mask;
    vec2 flow;
    if (vertexColor.r > 0.5) {
        vec2 c = uv * 2.0 - 1.0;
        float r = length(c);
        if (vertexColor.g > 0.5) {
            float age = vertexColor.b;
            float ring = exp(-pow((r - (0.25 + 0.7 * age)) * 7.0, 2.0)) * (1.0 - age);
            mask = ring * (1.0 - smoothstep(0.9, 1.0, r));
            flow = c / max(r, 0.001) * 0.45 + wander(c * 3.0, t * 2.0) * 0.4;
        } else {
            mask = 1.0 - smoothstep(0.3, 1.0, r);
            flow = wander(c * 7.0, t * 1.6);
        }
    } else {
        float across = abs(uv.y * 2.0 - 1.0);
        mask = (1.0 - smoothstep(0.2, 1.0, across)) * smoothstep(0.0, 0.18, uv.x) * (1.0 - smoothstep(0.9, 1.0, uv.x));
        // four ripples a block along it, three across, the air streaming from the hand towards the held thing
        float blocks = max(vertexColor.b * 32.0, 0.5);
        flow = wander(vec2(uv.x * blocks * 4.0 - t * 6.0, uv.y * 3.0), t * 1.3);
    }
    mask *= vertexColor.a;
    if (mask < 0.004) {
        discard;
    }
    vec2 screen = clipPos.xy / clipPos.w * 0.5 + 0.5;
    vec3 behind = texture(Sampler0, screen + flow * 0.011 * mask).rgb;
    fragColor = vec4(behind, min(1.0, mask * 25.0));
}
