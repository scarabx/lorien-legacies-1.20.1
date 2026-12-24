#version 150

// The tutorial's hologram (client/tutorial/Hologram): the picture of the scene, drawn on its own, laid over the
// world as one full-screen quad.

in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 texCoord0;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
}
