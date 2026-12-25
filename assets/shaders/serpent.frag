// The head of what swims in your trail: a viper from above, horned, with a mouth that opens as it comes closer.
in vec2 v_uv; in vec3 v_color; flat in vec4 v_misc; flat in vec2 v_tear;
out vec4 o;
uniform sampler2D u_noise;
uniform float u_time;
uniform float u_over;    // 1 on the finished picture, where colours are already developed
uniform float u_grey;
vec3 film(vec3 x) { x *= 0.92; x = clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); return pow(mix(vec3(dot(x, vec3(0.3, 0.55, 0.15))), x, 1.16 - u_grey), vec3(1.0 / 2.2)); }
void main() {
    float seed = v_misc.x, ready = v_misc.y, hurt = v_misc.z, shown = v_misc.w;
    vec2 p = v_uv; float px = max(fwidth(v_uv.x), fwidth(v_uv.y));
    float x = dot(p, v_tear), y = dot(p, vec2(-v_tear.y, v_tear.x)), ya = abs(y);
    float t = u_time + seed * 20.0, soft = px * 1.4;
    float n = textureLod(u_noise, vec2(x * 0.17 + seed, y * 0.21), 1.0).r, n2 = textureLod(u_noise, vec2(x * 0.42 - seed, ya * 0.50 + 0.3), 1.0).g;
    float gape = 0.10 + 0.62 * ready + 0.04 * sin(t * 5.0);
    // the skull: narrow neck, broad cheeks, blunt nose
    float w = 0.42 + 0.44 * exp(-pow((x + 0.20) * 1.9, 2.0)) - 0.16 * smoothstep(0.0, 1.0, x);
    float skull = max(ya - w, max(x - 1.22, -x - 1.55));
    skull = max(skull, length(vec2(max(x - 0.80, 0.0), ya * 0.95)) - 0.46);
    // the mouth, a wedge cut in from the front
    float mouth = ya - gape * max(0.0, x - 0.02) * 0.62;
    float jaw = max(skull, -mouth);
    // horns that sweep back
    float hx = -x - 0.02, hq = clamp(hx / 1.45, 0.0, 1.0), hy = 0.56 + 0.62 * hq - 0.40 * hq * hq, slope = (0.62 - 0.80 * hq) / 1.45;
    float horn = max(abs(ya - hy) / sqrt(1.0 + slope * slope) - 0.150 * sqrt(1.0 - hq), max(-hx, hx - 1.45));
    float d = min(jaw, horn);
    float solid = 1.0 - smoothstep(-soft, soft, d);
    vec3 fire = mix(v_color, vec3(1.0, 0.90, 0.55), 0.25 * ready + 0.6 * hurt);
    // skin: cold plates with light between them
    vec2 q = vec2(x * 1.25 + ya * 1.15, x * 1.25 - ya * 1.15) * 2.1, f = fract(q); float seam = min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y));
    float dome = clamp(-jaw * 2.2, 0.0, 1.0), brow = exp(-pow((ya - 0.30 - 0.12 * x) * 9.0, 2.0)) * smoothstep(0.75, 0.0, x) * smoothstep(-0.7, -0.2, x);
    float lip = 1.0 - (f.x + 1.0 - f.y) * 0.5, gap = 1.0 - smoothstep(0.04, 0.09 + 2.0 * soft, seam);
    vec3 col = (vec3(0.008, 0.016, 0.022) + fire * (0.05 + 0.24 * lip * lip) * (0.5 + n2)) * (0.35 + 0.85 * dome);
    col = mix(col, fire * (0.45 + 0.7 * ready), gap * 0.60 * smoothstep(0.9, -0.2, x));
    col += fire * brow * 0.9 + mix(fire, vec3(1.0), 0.2) * exp(-max(-jaw, 0.0) * 12.0) * 0.95;
    if (horn < jaw) col = mix(vec3(0.03, 0.07, 0.06), vec3(1.0, 0.96, 0.80), smoothstep(0.05, 1.0, hq)) * (0.35 + 0.65 * clamp(-horn * 9.0, 0.0, 1.0)) * (0.75 + 0.25 * sin(hq * 46.0));
    col += fire * exp(-ya * ya * 90.0) * smoothstep(0.35, -0.6, x) * 0.8;          // the spine runs up into it
    // eyes
    vec2 e = vec2(x - 0.16, ya - 0.43); e = vec2(e.x * 0.86 + e.y * 0.50, -e.x * 0.50 + e.y * 0.86);
    float eye = length(e / vec2(0.22, 0.115)), slit = smoothstep(0.10, 0.30, abs(e.x) / 0.22 + eye * 0.1);
    vec3 eyeC = mix(vec3(1.0, 0.72, 0.10), vec3(1.0, 0.24, 0.08), ready);
    col = mix(col, eyeC * 3.2 * slit, 1.0 - smoothstep(0.85, 1.0, eye)); col += eyeC * exp(-max(eye - 1.0, 0.0) * 2.4) * 0.45;
    col *= solid;
    // inside the mouth: heat, and two fangs that reach out of it
    float in1 = (1.0 - smoothstep(-soft, soft, max(skull, mouth))) * step(0.0, x);
    col += vec3(1.0, 0.16, 0.05) * in1 * (0.25 + 0.9 * ready) * smoothstep(1.2, 0.1, x);
    float fx = (x - 0.52) / 0.86, fy = ya - (0.10 + gape * 0.30) - 0.05 * fx * fx;
    float fang = max(abs(fy) - 0.070 * (1.0 - fx), max(-fx, fx - 1.0) * 0.86);
    float ivory = (1.0 - smoothstep(-soft, soft, fang)) * smoothstep(0.05, 0.35, ready + 0.2);
    col = mix(col, vec3(1.0, 0.95, 0.82) * (0.9 + 0.5 * (1.0 - fx)), ivory);
    float neck = smoothstep(-1.50, -1.05, x); solid *= neck;
    float cover = max(max(solid, in1 * 0.92), ivory);
    // its light
    float r = length(vec2(x * 0.8, y));
    col += v_color * exp(-max(r - 0.7, 0.0) * 2.4) * (0.10 + 0.30 * ready) * (1.0 - cover);
    float shade = exp(-max(r - 0.8, 0.0) * 1.9) * 0.6;
    float edge = 1.0 - smoothstep(2.1, 2.55, length(p));
    if (u_over > 0.5) { float out1 = (1.0 - smoothstep(0.0, 0.26, min(min(skull, horn), fang + step(ready, 0.0)))) * neck; o = vec4(film(col) * cover, max(cover, out1 * 0.80)) * shown; return; }
    o = vec4(col, max(cover, shade)) * edge * shown;
}
