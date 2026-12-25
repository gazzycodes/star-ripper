in vec2 a_corner;
in vec4 i_a;      // x, y, axis x, axis y (half length vector)
in vec4 i_b;      // half width, kind, seed, glow
in vec3 i_c;
uniform vec2 u_cam, u_half;
uniform float u_hollow;   // 1: a rim instead of a square, and its inner edge sits where the glow of the ring has ended
out vec2 v_uv; flat out vec4 v_b; out vec3 v_c; flat out float v_ratio;
void main() {
    vec2 c = a_corner;
    if (u_hollow > 0.5 && dot(c, c) < 0.25) c *= 4.0 * max(0.0, 0.90 - 8.0 * i_b.z);
    float len = max(length(i_a.zw), 1e-4);
    vec2 ax = i_a.zw / len, ay = vec2(-ax.y, ax.x);
    vec2 w = i_a.xy + ax * c.x * len + ay * c.y * i_b.x;
    v_uv = c; v_b = i_b; v_c = i_c; v_ratio = len / i_b.x;
    gl_Position = vec4((w - u_cam) / u_half, 0.0, 1.0);
}
