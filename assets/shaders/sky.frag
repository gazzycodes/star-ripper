// The clouds plus three depths of far stars. The far stars matter: they are what you see bend.
in vec2 v_uv;
out vec4 o;
uniform sampler2D u_neb;
uniform sampler2D u_white;
uniform vec2 u_cam;
uniform vec2 u_view;
uniform float u_time;
uniform float u_dim;
uniform vec2 u_px;       // world size of one pixel
vec3 layer(vec2 s, float par, float cell, float size, float seed) {
    vec2 w = (u_cam * par + s) / cell + seed;
    vec2 id = floor(w), f = fract(w);
    vec4 h = texelFetch(u_white, ivec2(id) & 63, 0);
    vec2 d = (f - 0.18 - 0.64 * h.xy) * cell;
    if (dot(d, d) > size * size * 47.6) return vec3(0.0);     // too far from the star in this cell to be lit: most of the sky
    vec4 k = texelFetch(u_white, (ivec2(id) + ivec2(17, 41)) & 63, 0);
    float m = pow(h.z, 7.0);
    float r = size * (0.55 + m);
    float tw = 0.75 + 0.25 * sin(u_time * (1.0 + 3.0 * k.x) + h.w * 40.0);
    float g = r * r / (dot(d, d) + r * r * 0.22);
    g = max(0.0, g - 0.05);
    vec3 tint = mix(vec3(1.0, 0.62, 0.42), vec3(0.55, 0.75, 1.0), k.y);
    return mix(vec3(1.0), tint, 0.7) * g * (0.05 + 1.5 * m) * tw * step(0.30, k.z);
}
// smooth enlargement of the small cloud picture (four taps), so no grid shows through
vec3 clouds(vec2 uv) {
    vec2 n = vec2(textureSize(u_neb, 0)); vec2 x = uv * n - 0.5; vec2 f = fract(x); x -= f;
    vec2 w0 = (1.0 - f) * (1.0 - f) * (1.0 - f) / 6.0, w1 = (4.0 - 6.0 * f * f + 3.0 * f * f * f) / 6.0, w3 = f * f * f / 6.0;
    vec2 w2 = 1.0 - w0 - w1 - w3, g0 = w0 + w1, g1 = w2 + w3;
    vec2 p0 = (x + w1 / g0 - 0.5) / n, p1 = (x + 1.5 + w3 / g1) / n;
    return (texture(u_neb, p0).rgb * g0.x + texture(u_neb, vec2(p1.x, p0.y)).rgb * g1.x) * g0.y
         + (texture(u_neb, vec2(p0.x, p1.y)).rgb * g0.x + texture(u_neb, p1).rgb * g1.x) * g1.y;
}
void main() {
    vec2 s = (v_uv - 0.5) * u_view;
    vec3 c = clouds(v_uv);
    float px = u_px.x;
    c += layer(s, 0.16, 1.55, px * 0.85, 3.1) * 0.8;
    c += layer(s, 0.26, 2.9, px * 1.15, 11.7) * 1.1;
    c += layer(s, 0.42, 6.1, px * 1.7, 29.3) * 1.7;
    o = vec4(c * u_dim, 1.0);
}
