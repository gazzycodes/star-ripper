// Gas clouds. Drawn small and stretched: clouds have no hard edges, so nobody can tell.
in vec2 v_uv;
out vec4 o;
uniform sampler2D u_noise;
uniform vec2 u_cam;      // world
uniform vec2 u_view;     // world size of the screen
uniform float u_time;
uniform vec3 u_deep, u_gasA, u_gasB, u_hot;
uniform float u_pulse;
uniform float u_shape;   // 0 torn veils, 1 long bands, 2 cells and rings
// Smooth curves through the texture (B-spline, four taps): thin glowing walls would show its grid otherwise.
vec4 soft(vec2 uv) {
    float n = float(textureSize(u_noise, 0).x);
    vec2 p = uv * n - 0.5, i = floor(p), f = p - i, f2 = f * f, f3 = f2 * f;
    vec2 w0 = (1.0 - 3.0 * f + 3.0 * f2 - f3) / 6.0, w1 = (4.0 - 6.0 * f2 + 3.0 * f3) / 6.0, w3 = f3 / 6.0, w2 = 1.0 - w0 - w1 - w3;
    vec2 g0 = w0 + w1, g1 = w2 + w3;
    vec2 h0 = (i - 0.5 + w1 / g0) / n, h1 = (i + 1.5 + w3 / g1) / n;
    return (texture(u_noise, h0) * g0.x + texture(u_noise, vec2(h1.x, h0.y)) * g1.x) * g0.y + (texture(u_noise, vec2(h0.x, h1.y)) * g0.x + texture(u_noise, h1) * g1.x) * g1.y;
}
void main() {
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
