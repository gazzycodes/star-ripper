in vec2 v_uv; out vec4 o;
uniform sampler2D u_tex; uniform vec2 u_px; uniform float u_gain;
void main() {
    vec3 s = texture(u_tex, v_uv + vec2(-1.0, 0.0) * u_px).rgb + texture(u_tex, v_uv + vec2(1.0, 0.0) * u_px).rgb
           + texture(u_tex, v_uv + vec2(0.0, 1.0) * u_px).rgb + texture(u_tex, v_uv + vec2(0.0, -1.0) * u_px).rgb;
    s += 2.0 * (texture(u_tex, v_uv + vec2(-0.5, 0.5) * u_px).rgb + texture(u_tex, v_uv + vec2(0.5, 0.5) * u_px).rgb
           + texture(u_tex, v_uv + vec2(0.5, -0.5) * u_px).rgb + texture(u_tex, v_uv + vec2(-0.5, -0.5) * u_px).rgb);
    o = vec4(s / 12.0 * u_gain, 1.0);
}
