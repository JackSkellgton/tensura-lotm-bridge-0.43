#version 150

// A coloured texture whose faintest parts are kept (vanilla's shaders drop all below a tenth), so fog has no rim.
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    fragColor = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
}
