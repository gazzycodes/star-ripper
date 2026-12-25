in vec2 v_uv; out vec4 o;
uniform sampler2D u_tex; uniform vec2 u_px; uniform float u_gain;
void main() {
    // four looks between the pixels, as wide as the eight they replace
    vec2 a = u_px * 0.577, b = vec2(a.x, -a.y);
    o = vec4((texture(u_tex, v_uv + a).rgb + texture(u_tex, v_uv - a).rgb + texture(u_tex, v_uv + b).rgb + texture(u_tex, v_uv - b).rgb) * 0.25 * u_gain, 1.0);
}
