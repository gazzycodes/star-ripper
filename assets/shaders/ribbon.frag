// Flowing filaments: the tail, the torn matter and the tether.
in vec4 v_uv; in vec3 v_color;
out vec4 o;
uniform sampler2D u_noise;
uniform float u_time;
uniform float u_flow;
uniform float u_pix;     // how much of the serpent's half width one pixel is
uniform float u_kind;    // 0 tail, 1 torn matter, 2 tether, 3 path line, 4 beam, 5 beam about to fire, 6 armor plate, 7 the serpent
uniform float u_over;    // 1 on the finished picture, where colours are already developed
uniform float u_grey;
vec3 film(vec3 x) { x *= 0.92; x = clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); return pow(mix(vec3(dot(x, vec3(0.3, 0.55, 0.15))), x, 1.16 - u_grey), vec3(1.0 / 2.2)); }
void main() {
    float v = v_uv.y, age = v_uv.z, k = v_uv.w;
    float e = 1.0 - abs(v);
    if (u_kind > 6.5) {                     // the serpent's body: overlapping plates that point at you, light running up its spine
        float y = v * 2.3, a = abs(y), px = u_pix, s = v_uv.x;
        float n = textureLod(u_noise, vec2(s * 0.030, v * 0.12), 1.0).r;
        float body = 1.0 - smoothstep(1.0 - px * 1.5, 1.0 + px * 1.5, a);
        float bow = asin(clamp(y, -1.0, 1.0));          // the plates lie round it, so they crowd together at the sides
        vec2 q = vec2(s + bow * 1.10, s - bow * 1.10) * 1.55, f = fract(q);
        float seam = min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y)), sm = px * 2.4;
        float gap = 1.0 - smoothstep(0.05, 0.05 + sm + 0.05, seam), lift = (f.x + f.y) * 0.5;
        float round1 = sqrt(max(0.0, 1.0 - a * a));
        float saddle = smoothstep(0.10, 0.18, 0.62 * abs(fract(s * 0.19) - 0.5) * 2.0 - a);          // darker and lighter diamonds down its back
        float run = pow(0.5 + 0.5 * sin(s * 0.42 + u_time * 10.0), 6.0);
        // black glass plates, each catching the light on its far lip, with the fire inside showing between them
        vec3 col = (vec3(0.008, 0.016, 0.022) + v_color * (0.05 + 0.26 * lift * lift * lift) * (0.5 + n)) * (0.30 + 0.90 * round1);
        col += v_color * smoothstep(0.80, 1.0, lift) * 0.55 * round1;
        col = mix(col, v_color * (0.55 + 1.1 * run + 0.9 * saddle) * (0.35 + 0.65 * round1), gap * 0.80);
        col += v_color * saddle * (0.16 + 0.20 * lift);
        col += mix(v_color, vec3(1.0), 0.25) * pow(1.0 - round1, 3.0) * 1.1;
        col += mix(v_color, vec3(1.0, 1.0, 0.92), 0.55) * exp(-a * a * 260.0) * (0.20 + 2.2 * run);
        float outline = (1.0 - smoothstep(1.0, 1.34, a)) * 0.80;
        float glow = exp(-max(a - 1.0, 0.0) * 2.6) * (1.0 - smoothstep(1.6, 2.3, a));
        if (u_over > 0.5) { o = vec4(film(col) * body, max(body, outline)) * k; return; }
        o = vec4(col * body + v_color * glow * 0.30 * (1.0 - body), max(body, glow * 0.55)) * k;
        return;
    }
    if (u_kind > 5.5) {                     // solid: dark metal, a hot rim outside, seams across it
        float n = texture(u_noise, vec2(v_uv.x * 0.05, v * 0.06)).r;
        float seam = smoothstep(0.93, 0.99, abs(fract(v_uv.x * 0.22) - 0.5) * 2.0);
        float rim = smoothstep(0.62, 0.86, v), inner = smoothstep(-0.70, -0.95, v), side = smoothstep(0.86, 1.0, age);
        vec3 c = vec3(0.10, 0.07, 0.17) * (0.6 + n) + v_color * (rim * 1.1 + inner * 0.35 + seam * 0.35 + side * 0.9);
        o = vec4(c, 1.0) * k;
        return;
    }
    if (u_kind > 4.5) {
        float dash = smoothstep(0.35, 0.5, abs(fract(v_uv.x * 0.42 - u_time * 1.6) - 0.5) + 0.12);
        o = vec4(v_color * exp(-v * v * 10.0) * dash * k * (1.0 - age * age), 0.0);
        return;
    }
    if (u_kind > 3.5) {
        float n = texture(u_noise, vec2(v_uv.x * 0.030 - u_time * 2.2, v * 0.12 + 0.3)).g;
        float n2 = texture(u_noise, vec2(v_uv.x * 0.075 - u_time * 3.4, v * 0.20 + 0.8)).r;
        float body = exp(-v * v * 5.0) * (0.35 + n * 0.9) + exp(-pow((abs(v) - 0.42 - n2 * 0.16) * 12.0, 2.0)) * 0.55;
        float core = exp(-v * v * 46.0) * (1.4 + n2);
        float end = 1.0 - smoothstep(0.72, 1.0, age);
        o = vec4((v_color * body * 1.2 + mix(v_color, vec3(1.0), 0.75) * core * 1.7) * k * end * e, 0.0);
        return;
    }
    if (u_kind > 2.5) {
        float g = exp(-v * v * 9.0);
        o = vec4(v_color * g * k, 0.0);
        return;
    }
    if (u_kind > 1.5) {
        float n = texture(u_noise, vec2(v_uv.x * 0.05 - u_time * 1.4, 0.37)).r - 0.5;
        float n2 = texture(u_noise, vec2(v_uv.x * 0.13 + u_time * 2.1, 0.71)).r - 0.5;
        float c = v - (n * 1.5 + n2 * 0.8) * age;
        float g = exp(-c * c * 60.0) * 1.7 + exp(-v * v * 7.0) * 0.28;
        o = vec4(v_color * g * k * e, 0.0);
        return;
    }
    float spread = 1.0 + age * 1.5;
    float along = v_uv.x * 0.028 - u_time * u_flow;
    vec4 a = texture(u_noise, vec2(along, v * 0.16 * spread + 0.2));
    float bend = v + (a.r - 0.5) * (0.35 + age * 0.9);
    vec4 b = texture(u_noise, vec2(along * 1.6 + 0.4, bend * 0.42));
    float fil = pow(b.g, 3.0) * 1.9 + pow(a.g, 4.0) * 1.1;
    float core = exp(-bend * bend * (16.0 - 9.0 * age)) * (1.0 - age * 0.55);
    float body = exp(-v * v * 3.2) * 0.26;
    float fade = pow(1.0 - age, 1.5) * smoothstep(0.0, 0.35, e);
    float whit = pow(core, 4.0) * pow(1.0 - age, 3.0);
    vec3 c = v_color * (fil * 1.25 + body * 0.8 + core * 0.55) + mix(v_color, vec3(1.0, 0.95, 0.88), 0.6) * whit * 1.5;
    o = vec4(c * fade * k, 0.0);
}
