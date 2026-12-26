#version 150

// Telekinesis's heat haze (client/telekinesis/Haze): what is behind, bent a little. The fragment shader reads the
// finished view (a copy of it) at its own place on the screen, a little off.

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vertexColor;
out vec2 texCoord0;
out vec4 clipPos;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    clipPos = gl_Position;
    vertexColor = Color;
    texCoord0 = UV0;
}
