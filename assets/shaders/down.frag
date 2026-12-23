in vec2 v_uv; out vec4 o;
uniform sampler2D u_tex; uniform vec2 u_px; uniform float u_first;
vec3 t(vec2 d) { return min(texture(u_tex, v_uv + d * u_px).rgb, vec3(24.0)); }
float w(vec3 c) { return 1.0 / (1.0 + max(c.r, max(c.g, c.b)) * 0.5); }
void main() {
    vec3 a = t(vec2(-1.0, -1.0)), b = t(vec2(1.0, -1.0)), c = t(vec2(-1.0, 1.0)), d = t(vec2(1.0, 1.0)), e = t(vec2(0.0));
    if (u_first > 0.5) {   // calm single bright pixels so far stars don't flicker
        float wa = w(a), wb = w(b), wc = w(c), wd = w(d), we = w(e) * 4.0;
        o = vec4((a * wa + b * wb + c * wc + d * wd + e * we) / (wa + wb + wc + wd + we), 1.0);
    } else o = vec4((a + b + c + d + e * 4.0) * 0.125, 1.0);
}
