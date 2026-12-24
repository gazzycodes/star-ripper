// One star: boiling surface, corona, and the teardrop it is pulled into while you rip it.
in vec2 v_uv; in vec3 v_color; flat in vec4 v_misc; flat in vec2 v_tear;
out vec4 o;
uniform sampler2D u_noise;
uniform float u_time;
void main() {
    float seed = v_misc.x, damage = v_misc.y, tear = v_misc.z, kind = v_misc.w;
    vec2 p = v_uv;
    float d0 = max(length(p), 1e-4);
    vec2 dir = p / d0;
    float al = dot(dir, v_tear);
    float ang = atan(dir.y, dir.x);
    // Roche shape: a point toward you, pinched sides
    float reach = kind > 1.5 && kind < 2.5 ? 0.36 : 1.0;
    float lobe = pow(max(al, 0.0), mix(26.0, 14.0, reach)) * 0.95 * reach + pow(max(al, 0.0), 3.0) * 0.20 * reach - 0.10 * reach * (1.0 - al * al);
    float boil = texture(u_noise, vec2(ang * 0.4775 + seed, u_time * 0.05 + seed * 3.0)).r - 0.5;
    float R = 1.0 + tear * lobe + boil * (0.05 + 0.20 * tear + 0.10 * damage);
    float d = d0 / R;
    float giant = step(1.5, kind) * (1.0 - step(2.5, kind));
    float cinder = step(0.5, kind) * (1.0 - step(1.5, kind));
    float pulsar = step(2.5, kind) * (1.0 - step(3.5, kind));
    float dense = step(3.5, kind);
    float t = u_time * mix(1.0, 0.45, giant) + seed * 20.0;

    vec3 col = vec3(0.0);
    float cover = 0.0;
    vec3 base = v_color;
    float edge = fwidth(d) * 1.2 + 0.004;
    if (d < 1.0 + edge) {
        vec2 n2 = p / R;
        float z = sqrt(max(0.0, 1.0 - dot(n2, n2)));
        vec2 s = n2 / (0.55 + z) * mix(0.26, 0.48, giant);
        s += vec2(seed, seed * 1.7) + vec2(t * 0.012, t * 0.004);
        vec4 a = texture(u_noise, s + vec2(0.0, t * 0.010));
        vec4 b = texture(u_noise, s * 2.3 + (a.rb - 0.5) * 0.30 - vec2(t * 0.022, 0.0));
        float plasma = a.r * 0.55 + b.r * 0.45;
        float vein = pow(b.g * 0.65 + a.g * 0.35, 3.0);
        float limb = pow(1.0 - z, 2.6);
        if (cinder > 0.5) {
            float crack = smoothstep(0.62 - damage * 0.35, 0.86, b.g * 0.7 + a.g * 0.3);
            col = vec3(0.012, 0.012, 0.020) * (0.4 + plasma) + vec3(0.10, 0.17, 0.34) * limb * 0.8;
            col += vec3(1.0, 0.16, 0.05) * crack * (0.95 + damage * 3.5);
        } else {
            float heat = smoothstep(0.28, 0.80, plasma);
            vec3 dark = base * base * 0.16 + base * 0.035;
            vec3 hot = mix(base, vec3(1.0, 0.90, 0.74), 0.42) * 1.9;
            col = mix(dark, base * 0.95, heat * heat);
            col = mix(col, hot, smoothstep(0.68, 1.12, heat * 0.72 + vein * 0.62 + damage * 0.42));
            col += hot * vein * (0.35 + damage * 1.6 + tear * 0.7);
            col += base * limb * 1.5;
            if (dense > 0.5) {          // plates of cooled crust with the fire showing between them
                float plate = b.g * 0.62 + a.g * 0.38;
                float open = 0.60 - damage * 0.34 - tear * 0.10;
                float crack = smoothstep(open, open + 0.16, plate);
                vec3 crust = (base * 0.028 + vec3(0.010, 0.008, 0.016)) * (0.3 + plasma * 1.2);
                crust += (base * 0.6 + 0.12) * limb * 0.55;
                col = mix(crust, hot * 1.5, crack);
                col += base * smoothstep(open - 0.14, open, plate) * 0.45;
            }
            if (pulsar > 0.5) {         // small, white hot, spinning far too fast
                float stripe = 0.5 + 0.5 * sin(n2.x * 9.0 + n2.y * 4.0 + u_time * 26.0 + plasma * 5.0);
                col = mix(base, vec3(1.0), 0.45) * (0.9 + 1.3 * stripe * z + 1.6 * limb);
            }
            col += hot * pow(max(al, 0.0), mix(20.0, 8.0, reach)) * tear * (0.6 + d * 1.6) * reach;
        }
        cover = 1.0 - smoothstep(1.0 - edge, 1.0 + edge, d);
        col *= cover;
    }
    // corona: glow plus slow streamers
    float out1 = max(d - 1.0, 0.0);
    float fade = 1.0 - smoothstep(1.35, 2.55, d0);
    if (cinder < 0.5) {
        float st = texture(u_noise, vec2(ang * 0.3183 * 1.5 + seed, d * 0.10 - t * 0.030)).r;
        float st2 = texture(u_noise, vec2(ang * 0.3183 * 4.0 - seed, d * 0.22 - t * 0.055)).g;
        float glow = exp(-out1 * 4.6) * 0.62 + exp(-out1 * 1.7) * 0.13;
        float flare = exp(-out1 * mix(3.4, 2.2, st)) * pow(st, 2.0) * 1.7 * (0.5 + st2);
        vec3 cor = base * (glow + flare) * (0.85 + tear * 0.8 + damage * 0.5);
        cor += mix(base, vec3(1.0, 0.9, 0.75), 0.4) * exp(-out1 * 16.0) * 0.6;
        if (dense > 0.5) cor *= 0.62;
        if (pulsar > 0.5) cor = base * (exp(-out1 * 2.4) * 0.9 + exp(-out1 * 0.9) * 0.16);
        col += cor * (1.0 - cover) * fade;
    } else {
        col += vec3(0.10, 0.18, 0.40) * exp(-out1 * 9.0) * 0.35 * (1.0 - cover) * fade;
    }
    o = vec4(col, cover);
}
