in vec2 a_corner;
in vec4 i_a;      // x, y, axis x, axis y (half length vector)
in vec4 i_b;      // half width, kind, seed, glow
in vec3 i_c;
uniform vec2 u_cam, u_half;
out vec2 v_uv; flat out vec4 v_b; out vec3 v_c; flat out float v_ratio;
void main() {
    float len = max(length(i_a.zw), 1e-4);
    vec2 ax = i_a.zw / len, ay = vec2(-ax.y, ax.x);
    vec2 w = i_a.xy + ax * a_corner.x * len + ay * a_corner.y * i_b.x;
    v_uv = a_corner; v_b = i_b; v_c = i_c; v_ratio = len / i_b.x;
    gl_Position = vec4((w - u_cam) / u_half, 0.0, 1.0);
}
