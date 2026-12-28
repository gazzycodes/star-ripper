// The far stars, one small square each instead of a search at every pixel of the sky. The sums are the same as in sky.frag.
in vec2 a_corner;
in vec3 i_cell;          // which cell of the endless sky, and which of the three depths
uniform sampler2D u_white;
uniform vec2 u_cam, u_view;
uniform float u_time, u_dim, u_pixel;
out vec2 v_d, v_at; flat out vec3 v_col; flat out float v_r2;
void main() {
    int l = int(i_cell.z + 0.5);
    float par = l == 0 ? 0.16 : l == 1 ? 0.26 : 0.42, cell = l == 0 ? 1.55 : l == 1 ? 2.9 : 6.1, size = u_pixel * (l == 0 ? 0.85 : l == 1 ? 1.15 : 1.7), seed = l == 0 ? 3.1 : l == 1 ? 11.7 : 29.3, k0 = l == 0 ? 0.8 : l == 1 ? 1.1 : 1.7;
    ivec2 id = ivec2(floor(i_cell.xy + 0.5));
    vec4 h = texelFetch(u_white, id & 63, 0), k = texelFetch(u_white, (id + ivec2(17, 41)) & 63, 0);
    float m = pow(h.z, 7.0), r = size * (0.55 + m), tw = 0.75 + 0.25 * sin(u_time * (1.0 + 3.0 * k.x) + h.w * 40.0);
    v_col = mix(vec3(1.0), mix(vec3(1.0, 0.62, 0.42), vec3(0.55, 0.75, 1.0), k.y), 0.7) * (0.05 + 1.5 * m) * tw * k0 * u_dim;
    v_r2 = r * r;
    v_d = a_corner * r * 4.45 * step(0.30, k.z);          // past this distance it adds nothing
    vec2 s = (vec2(id) + 0.18 + 0.64 * h.xy - seed) * cell - u_cam * par + v_d;
    v_at = (s / u_view + vec2(0.0, -0.10)) * vec2(1.0, u_view.y / u_view.x) * 2.0;      // from the middle of the black sun, as in sky.frag
    gl_Position = vec4(s / u_view * 2.0, 0.0, 1.0);
}
