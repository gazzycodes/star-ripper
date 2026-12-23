// You, before the black hole: a comet's head, then a tight blue neutron star.
in vec2 v_uv; in vec3 v_color; flat in vec4 v_misc; flat in vec2 v_tear;
out vec4 o;
uniform sampler2D u_noise;
uniform float u_time;
void main() {
    float dense = v_misc.x, amount = v_misc.y, speed = v_misc.z;
    vec2 p = v_uv;                 // 1 = your radius
    float al = dot(p, v_tear), ac = dot(p, vec2(-v_tear.y, v_tear.x));
    vec2 q = vec2(al > 0.0 ? al * (1.0 + speed * 0.25) : al * (1.0 - speed * 0.45), ac * (1.0 + speed * 0.12));
    float d = length(q);
    float fade = 1.0 - smoothstep(3.6, 6.0, length(p));
    float n = texture(u_noise, q * 0.10 - v_tear * u_time * 0.5).r;
    float core = 1.0 - smoothstep(0.62, 0.98, d);
    float halo = 0.55 / (0.35 + d * d) * (0.7 + 0.6 * n);
    vec3 tint = mix(v_color, vec3(0.35, 0.65, 1.0), dense * 0.6);
    vec3 c = tint * halo * 1.1 + mix(vec3(1.0, 0.95, 0.88), vec3(0.75, 0.90, 1.0), dense) * (core * 3.2 + exp(-d * d * 1.4) * 1.1);
    // bow glow ahead of you
    float bow = exp(-pow(d - 1.35, 2.0) * 14.0) * smoothstep(-0.2, 1.4, al) * speed;
    c += tint * bow * 1.6;
    // neutron star: two thin beams
    float ang = u_time * 5.0;
    vec2 b = vec2(cos(ang), sin(ang));
    float bl = abs(dot(p, b)), bc = abs(dot(p, vec2(-b.y, b.x)));
    c += vec3(0.45, 0.75, 1.0) * dense * exp(-bc * (7.0 - bl * 0.6)) * exp(-bl * 0.55) * 1.6;
    o = vec4(c * amount * fade, 0.0);
}
