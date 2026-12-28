in vec2 v_d, v_at; flat in vec3 v_col; flat in float v_r2;
uniform float u_eclipse;
out vec4 o;
void main() {
    o = vec4(v_col * max(0.0, v_r2 / (dot(v_d, v_d) + v_r2 * 0.22) - 0.05), 0.0);
    if (u_eclipse > 0.002) o *= mix(1.0, 0.45 * smoothstep(-0.012, 0.004, length(v_at) - 0.66), u_eclipse);
}
