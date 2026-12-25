// One galaxy on the map: two arms of cloud and star dust turning round a bright heart.
in vec2 v_uv;
out vec4 o;
uniform sampler2D u_noise;
uniform sampler2D u_white;
uniform vec3 u_a, u_b, u_hot;
uniform float u_time, u_lit, u_seed;
// Reads the noise round a circle. The angle jumps once per turn, and there a phone would guess a far too coarse picture and leave a seam: so the size of a pixel is worked out, never guessed.
vec4 around(vec2 uv, float turns, float r, float px) { return textureLod(u_noise, uv, clamp(log2(NOISE * turns * px / (6.2832 * max(r, 0.02))), 0.0, 5.0)); }
void main() {
    float px = 2.0 * fwidth(v_uv.x);
    vec2 p = (v_uv - 0.5) * 2.0;
    float tilt = 0.45 + u_seed * 0.9; float c = cos(tilt), s = sin(tilt);
    p = vec2(c * p.x + s * p.y, (-s * p.x + c * p.y) * (1.25 + 0.45 * fract(u_seed * 7.3)));
    float r = length(p), an = atan(p.y, p.x);
    float sw = an + log(max(r, 0.02)) * (2.3 + fract(u_seed * 3.1)) - u_time * 0.16;
    float arm = pow(0.5 + 0.5 * cos(sw * 2.0), 2.2);
    float arm2 = pow(0.5 + 0.5 * cos(sw * 2.0 + 1.9), 5.0);
    vec2 q = vec2(cos(sw - an * 0.0) , sin(sw)) * r;
    float n = around(vec2(sw * 0.3183, r * 0.55 + u_seed), 2.0, r, px).r, n2 = texture(u_noise, q * 0.42 + u_seed * 3.0).g;
    float fall = exp(-r * 2.7) * smoothstep(1.0, 0.72, r);
    float gas = arm * (0.30 + 1.25 * n * n) + 0.10;
    vec3 col = mix(u_b, u_a, smoothstep(0.12, 0.62, r + (n - 0.5) * 0.3)) * gas * fall * 9.0;
    col += u_hot * arm2 * pow(n2, 2.0) * fall * 4.2;
    vec2 g = q * 17.0; vec4 h = texelFetch(u_white, ivec2(floor(g)) & 63, 0); vec2 f = fract(g) - 0.2 - 0.6 * h.xy;
    col += vec3(1.0, 0.93, 0.86) * exp(-dot(f, f) * 46.0) * step(0.62, h.z) * (0.25 + arm) * fall * 4.0;
    col += mix(u_hot, vec3(1.0, 0.95, 0.88), 0.65) * (exp(-r * r * 85.0) * 1.7 + exp(-r * 9.0) * 0.75);
    float grey = dot(col, vec3(0.33));
    col = mix(vec3(grey) * vec3(0.55, 0.52, 0.80) * 0.34, col, u_lit);
    col = col / (1.0 + col * 0.55);
    o = vec4(pow(max(col, 0.0), vec3(1.0 / 1.7)), 0.0);
}
