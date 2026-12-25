// Gas clouds. Drawn small and stretched: clouds have no hard edges, so nobody can tell.
in vec2 v_uv;
out vec4 o;
uniform sampler2D u_noise;
uniform vec2 u_cam;      // world
uniform vec2 u_view;     // world size of the screen
uniform float u_time;
uniform vec3 u_deep, u_gasA, u_gasB, u_hot;
uniform float u_pulse;
uniform float u_shape;   // 0 torn veils, 1 long bands, 2 cells and rings, 3 northern lights, 4 whirlpools, 5 mother of pearl, 6 stained glass, 7 silk
// Smooth curves through the texture (B-spline, four taps): thin glowing walls would show its grid otherwise.
vec4 soft(vec2 uv) {
    float n = float(textureSize(u_noise, 0).x);
    vec2 p = uv * n - 0.5, i = floor(p), f = p - i, f2 = f * f, f3 = f2 * f;
    vec2 w0 = (1.0 - 3.0 * f + 3.0 * f2 - f3) / 6.0, w1 = (4.0 - 6.0 * f2 + 3.0 * f3) / 6.0, w3 = f3 / 6.0, w2 = 1.0 - w0 - w1 - w3;
    vec2 g0 = w0 + w1, g1 = w2 + w3;
    vec2 h0 = (i - 0.5 + w1 / g0) / n, h1 = (i + 1.5 + w3 / g1) / n;
    return (textureLod(u_noise, h0, 0.0) * g0.x + textureLod(u_noise, vec2(h1.x, h0.y), 0.0) * g1.x) * g0.y + (textureLod(u_noise, vec2(h0.x, h1.y), 0.0) * g0.x + textureLod(u_noise, h1, 0.0) * g1.x) * g1.y;
}
// Hanging curtains of light: a sharp lower hem, rays that fade upward.
vec3 curtains(vec2 w, float t) {
    vec3 c = vec3(0.0);
    for (int i = 0; i < 2; i++) {
        float k = float(i) * 1.6, high = 34.0 + 7.0 * k;
        float row = floor(w.y / high);
        for (int j = 0; j < 2; j++) {
            float r = row - float(j), id = r * 0.371 + k * 0.713;
            float hem = soft(vec2(w.x * 0.0046 + id, id * 1.7 + t * 1.2)).r * 20.0 + textureLod(u_noise, vec2(w.x * 0.0125 - id, id + t), 0.0).b * 6.0;
            float y = w.y - r * high - hem - 2.0;
            float fold = w.x * 0.030 + textureLod(u_noise, vec2(w.x * 0.009 + id, 0.5 + t * 2.0), 0.0).b * 0.9;
            float ray = textureLod(u_noise, vec2(fold, id + t * 3.0), 0.0).r * 0.65 + textureLod(u_noise, vec2(fold * 3.1, id - t * 5.0), 0.0).r * 0.35;
            ray = 0.25 + 1.5 * ray * ray;
            float body = smoothstep(-1.2, 2.2, y) * exp(-max(y, 0.0) * (0.060 + 0.018 * k) / (0.55 + 0.75 * ray)) * (1.0 - smoothstep(18.0, 39.0, y));
            float lit = smoothstep(0.38, 0.66, textureLod(u_noise, vec2(w.x * 0.0028 + id * 3.0, 0.2 + t), 0.0).r);
            vec3 tint = mix(u_gasA * 1.1 + u_hot * 0.24 * exp(-max(y, 0.0) * 0.22), u_gasB * 1.5, smoothstep(3.0, 21.0, y));
            c += tint * body * ray * lit * (1.15 - 0.25 * k);
        }
        w = w * 0.87 + vec2(71.0, 23.0);
    }
    return c;
}
// Everything turns round slow dark drains.
vec3 whirl(vec2 w, float t) {
    float cell = 62.0; vec2 g = floor(w / cell); vec2 q = w; float dark = 0.0, rim = 0.0;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        vec2 id = g + vec2(i, j); vec4 h = textureLod(u_noise, id * vec2(0.137, 0.219) + 0.05, 0.0);
        vec2 at = (id + 0.5 + (h.rg - 0.5) * 0.9) * cell; float size = 9.0 + 16.0 * h.b;
        vec2 d = w - at; float r = length(d);
        float turn = 5.6 * exp(-r / size * 0.85) * (h.r > 0.5 ? 1.0 : -1.0);
        float ca = cos(turn), sa = sin(turn);
        q += (mat2(ca, sa, -sa, ca) * d - d) * smoothstep(cell * 0.95, cell * 0.35, r);
        dark = max(dark, 1.0 - smoothstep(size * 0.16, size * 0.62, r));
        rim += exp(-pow((r - size * 0.62) / (size * 0.18), 2.0)) * 0.5;
    }
    vec4 a = soft(q * 0.0085 + t * 0.4); vec4 b = texture(u_noise, q * 0.027 + (a.rb - 0.5) * 0.25);
    float gas = smoothstep(0.36, 0.84, a.r * 0.66 + b.r * 0.34), arm = pow(clamp(a.g * 0.55 + b.g * 0.45, 0.0, 1.0), 4.0);
    vec3 c = u_gasA * gas * gas * 1.0 + u_gasB * smoothstep(0.42, 0.85, a.b) * 0.7 + mix(u_gasA, u_hot, 0.7) * arm * (1.1 + rim * 1.4);
    return c * (1.0 - 0.94 * dark);
}
// Thin films: colour runs along soft contour lines.
vec3 pearl(vec2 w, float t) {
    vec2 p = w * 0.0072; vec4 a = soft(p + t * 0.5); vec4 b = soft(p * 1.9 + (a.rb - 0.5) * 0.35 - t);
    float f = a.r * 0.7 + b.r * 0.3, h = f * 21.0;
    vec3 band = 0.5 + 0.5 * cos(h + vec3(0.0, 2.1, 4.2));
    float line = pow(0.5 + 0.5 * cos(h * 2.0), 7.0);
    float veil = smoothstep(0.30, 0.80, b.b * 0.5 + a.g * 0.5);
    vec3 c = mix(u_gasA, u_gasB, band.x) * (0.30 + 0.75 * veil * veil);
    c += (u_gasA * band.y + u_gasB * band.z + u_hot * 0.10 * band.x) * veil * 0.55;
    c += mix(u_gasB, u_hot, 0.45) * line * (0.10 + 0.42 * veil * veil);
    return c;
}
// Huge panes of coloured glass with light caught in the seams.
vec3 glass(vec2 w, float t) {
    vec4 n = soft(w * 0.0050 + t * 0.3); vec2 p = w / 27.0 + (n.rb - 0.5) * 1.5; vec2 g = floor(p), f = p - g;
    float a = 9.0, b = 9.0; vec2 id = vec2(0.0), at = vec2(0.0);
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        vec2 c = vec2(i, j); vec2 h = textureLod(u_noise, (g + c) * vec2(0.137, 0.219) + 0.07, 0.0).rb; vec2 d = c + 0.5 + (h - 0.5) * 1.5 - f; float r = dot(d, d);
        if (r < a) { b = a; a = r; id = g + c; at = d; } else if (r < b) b = r;
    }
    float seam = sqrt(b) - sqrt(a); vec4 h = textureLod(u_noise, id * vec2(0.311, 0.173) + 0.4, 0.0);
    float lean = 0.5 + 0.5 * sin(dot(at, vec2(h.r - 0.5, h.b - 0.5)) * 9.0 + h.g * 9.0);
    float dust = textureLod(u_noise, w * 0.021 + h.rb, 0.0).r, lit = smoothstep(0.34, 0.70, n.r * 0.6 + h.r * 0.4);
    vec3 c = mix(u_gasA, u_gasB, smoothstep(0.40, 0.60, h.b)) * (0.22 + 0.95 * lean * lean * lit) * (0.65 + 0.7 * dust);
    c += mix(u_gasA, u_hot, 0.55) * exp(-seam * 17.0) * (0.12 + 0.75 * lit * lit);
    return c + u_hot * exp(-seam * 48.0) * 0.30 * lit;
}
// Sheets of silk in a slow wind: long folds, bright where they turn to the light.
vec3 silk(vec2 w, float t) {
    vec3 c = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        float k = float(i); vec2 p = mat2(0.80, 0.60, -0.60, 0.80) * (w * (0.0105 + 0.0035 * k)) + k * 0.37;
        vec4 a = soft(p * vec2(0.30, 0.62) + vec2(t * 0.6, -t * 0.4) + k * 0.21); float y = p.y * 5.2 + (a.r - 0.5) * 6.5 + (a.b - 0.5) * 2.0;
        float fold = 0.5 + 0.5 * sin(y), shine = pow(fold, 9.0), sheet = smoothstep(0.30, 0.72, soft(p * 0.42 + 0.5 + k * 0.31).b);
        c = mix(c, vec3(0.0), 0.35 * sheet * (1.0 - fold));
        c += (mix(u_gasA, u_gasB, clamp(k * 0.5 + (a.g - 0.4) * 0.8, 0.0, 1.0)) * (0.10 + 0.72 * fold * fold) + mix(u_gasB, u_hot, 0.6) * shine * 0.34) * sheet * (0.95 - 0.18 * k);
    }
    return c;
}
void main() {
    if (u_shape > 2.5) {
        vec2 v = u_cam * 0.16 + (v_uv - 0.5) * u_view * 0.62; float tt = u_time * 0.0035;
        vec3 c = u_deep + (u_shape < 3.5 ? curtains(v, tt) * 0.85 : u_shape < 4.5 ? whirl(v, tt) * 0.46 : u_shape < 5.5 ? pearl(v, tt) * 0.42 : u_shape < 6.5 ? glass(v, tt) * 0.47 : silk(v, tt) * 0.47) * (1.0 + u_pulse * 0.25);
        o = vec4(c, 1.0); return;
    }
    vec2 s = (v_uv - 0.5) * u_view;
    vec2 p = (u_cam * 0.16 + s * 0.62) * 0.0115;
    vec2 far = (u_cam * 0.07 + s * 0.55) * 0.0085 + 0.37;
    if (u_shape > 0.5 && u_shape < 1.5) {        // combed out along one direction, like rings seen from the side
        mat2 m = mat2(0.88, 0.47, -0.47, 0.88);
        p = m * p; p *= vec2(0.34, 1.55); p.y += 0.05 * sin(p.x * 14.0);
        far = m * far; far *= vec2(0.40, 1.35);
    }
    float t = u_time * 0.0035;
    vec4 w = u_shape > 1.5 ? soft(p * 0.55 + vec2(t, -t * 0.7)) : texture(u_noise, p * 0.55 + vec2(t, -t * 0.7));
    vec2 q = p + (w.rb - 0.5) * 0.34;
    vec4 a = u_shape > 1.5 ? soft(q * 1.15 - t * 0.6) : texture(u_noise, q * 1.15 - t * 0.6);
    vec2 q2 = q + (a.br - 0.5) * 0.10;
    vec4 b = texture(u_noise, q2 * 2.9 + t);
    vec4 f = texture(u_noise, far + (w.br - 0.5) * 0.22);

    float gas = smoothstep(0.34, 0.86, a.r * 0.68 + b.r * 0.32);
    float gas2 = smoothstep(0.40, 0.90, f.b * 0.75 + b.b * 0.25);
    float dust = smoothstep(0.42, 0.72, texture(u_noise, q * 1.9 + 0.31).r);
    float ridge = a.g * 0.6 + b.g * 0.4;
    float vein = pow(clamp(ridge, 0.0, 1.0), 5.0) * gas;

    if (u_shape > 1.5) {                         // glowing cell walls around empty bubbles
        vec4 a2 = a, b2 = b, f2 = soft(far + (w.br - 0.5) * 0.22);
        float wall = exp(-pow((a2.r - 0.52 + (b2.r - 0.5) * 0.10) * 14.0, 2.0));
        float wall2 = exp(-pow((f2.b - 0.55 + (b2.b - 0.5) * 0.08) * 18.0, 2.0));
        gas = gas * 0.55 + wall * 0.42; gas2 = gas2 * 0.75 + wall2 * 0.35;
        vein = pow(wall, 3.0) * (0.10 + 0.30 * b.g);
        dust *= 0.6;
    }
    vec3 c = u_deep;
    c += u_gasB * gas2 * gas2 * 0.55;
    c += u_gasA * gas * gas * 0.85;
    c += mix(u_gasA, u_hot, 0.65) * vein * (1.5 + u_pulse * 0.8);
    c += u_hot * pow(gas, 6.0) * 0.55;
    c *= mix(1.0, 0.20, dust * smoothstep(0.15, 0.75, gas));
    o = vec4(c, 1.0);
}
