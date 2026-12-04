#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

// A mob burned by Lumen's fireball (client/fire/Bodies). The vertex colour carries what the fragment
// shader needs instead of a tint: red = how far it has burned (ash) or how hot it is (molten iron),
// green = the last heat in the ash, blue = which (below 0.5 ash, above molten), alpha = the molten flow.

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 IViewRotMat;
uniform int FogShape;

uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

out float vertexDistance;
out vec4 shade;
out vec4 params;
out vec4 lightMapColor;
out vec2 texCoord0;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexDistance = fog_distance(ModelViewMat, IViewRotMat * Position, FogShape);
    shade = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, vec4(1.0));
    params = Color;
    lightMapColor = texelFetch(Sampler2, UV2 / 16, 0);
    texCoord0 = UV0;
}
