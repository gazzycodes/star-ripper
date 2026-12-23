// Gas clouds. Drawn small and stretched: clouds have no hard edges, so nobody can tell.
in vec2 v_uv;
out vec4 o;
uniform sampler2D u_noise;
uniform vec2 u_cam;      // world
uniform vec2 u_view;     // world size of the screen
uniform float u_time;
uniform vec3 u_deep, u_gasA, u_gasB, u_hot;
uniform float u_pulse;
void main() {
    vec2 s = (v_uv - 0.5) * u_view;
    vec2 p = (u_cam * 0.16 + s * 0.62) * 0.0115;
    vec2 far = (u_cam * 0.07 + s * 0.55) * 0.0085 + 0.37;
    float t = u_time * 0.0035;
    vec4 w = texture(u_noise, p * 0.55 + vec2(t, -t * 0.7));
    vec2 q = p + (w.rb - 0.5) * 0.34;
    vec4 a = texture(u_noise, q * 1.15 - t * 0.6);
    vec2 q2 = q + (a.br - 0.5) * 0.10;
    vec4 b = texture(u_noise, q2 * 2.9 + t);
    vec4 f = texture(u_noise, far + (w.br - 0.5) * 0.22);

    float gas = smoothstep(0.34, 0.86, a.r * 0.68 + b.r * 0.32);
    float gas2 = smoothstep(0.40, 0.90, f.b * 0.75 + b.b * 0.25);
    float dust = smoothstep(0.42, 0.72, texture(u_noise, q * 1.9 + 0.31).r);
    float ridge = a.g * 0.6 + b.g * 0.4;
    float vein = pow(clamp(ridge, 0.0, 1.0), 5.0) * gas;

    vec3 c = u_deep;
    c += u_gasB * gas2 * gas2 * 0.55;
    c += u_gasA * gas * gas * 0.85;
    c += mix(u_gasA, u_hot, 0.65) * vein * (1.5 + u_pulse * 0.8);
    c += u_hot * pow(gas, 6.0) * 0.55;
    c *= mix(1.0, 0.20, dust * smoothstep(0.15, 0.75, gas));
    o = vec4(c, 1.0);
}
