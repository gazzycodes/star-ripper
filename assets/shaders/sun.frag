// One star: boiling surface, corona, and the teardrop it is pulled into while you rip it.
in vec2 v_uv; in vec3 v_color; flat in vec4 v_misc; flat in vec2 v_tear;
out vec4 o;
uniform sampler2D u_noise;
uniform float u_time;
// Reads the noise round a circle. The angle jumps once per turn, and there a phone would guess a far too coarse picture and leave a seam: so the size of a pixel is worked out, never guessed.
vec4 around(vec2 uv, float more, float base) { return textureLod(u_noise, uv, clamp(base + more, 0.0, 5.0)); }
float fine(float r, float px) { return log2(NOISE * px / (6.2832 * max(r, 0.02))); }          // [more] is the logarithm of how often the picture goes round
void main() {
    vec2 pix = fwidth(v_uv); float px = max(pix.x, pix.y);          // the size of a pixel. Taken before anything branches: a phone only knows it while all neighbours do the same

    float seed = v_misc.x, damage = v_misc.y, tear = v_misc.z, kind = v_misc.w;
    vec2 p = v_uv;
    if (kind > 4.5 && kind < 5.5) {          // a rogue hole: nothing in the middle, stolen fire around it
        float r = length(p), an = atan(p.y, p.x), fr = fine(r, px);
        float x = r - 1.0;
        float arm = around(vec2(an * 0.3183 + log(max(r, 0.2)) * 0.62 + u_time * 0.10 + seed, r * 0.10 - u_time * 0.12), 1.0, fr).r;
        float arm2 = around(vec2(an * 0.6366 + log(max(r, 0.2)) * 1.1 + u_time * 0.17, r * 0.21 - u_time * 0.2 + seed), 2.0, fr).g;
        float disk = smoothstep(0.0, 0.10, x) * exp(-x * 2.1) * (0.25 + 1.5 * arm * arm + 1.4 * pow(arm2, 3.0));
        disk *= 1.0 + 0.55 * sin(an + u_time * 0.4);
        float cold = step(v_color.r, v_color.b);        // a wormhole is the same thing in blue, and you can see through it
        vec3 col = mix(v_color, mix(vec3(1.0, 0.86, 0.62), vec3(0.62, 0.90, 1.0), cold), exp(-max(x, 0.0) * 5.0)) * disk * 1.35;
        float lip = x * 22.0 - 0.8; col += mix(vec3(1.0, 0.80, 0.55), vec3(0.50, 0.85, 1.0), cold) * exp(-lip * lip) * (1.5 + cold);
        float in1 = 1.0 - smoothstep(0.97, 1.02, r);
        col *= 1.0 - in1;
        if (cold > 0.5) {                     // the other side: light rushing past
            float dp = 0.22 / max(r, 0.05) + u_time * 0.9;
            float st = around(vec2(an * 0.6366 + dp * 0.05, dp * 0.35), 2.0, fr).g;
            col += (vec3(0.10, 0.32, 0.75) * smoothstep(0.1, 1.0, r) + vec3(0.7, 0.95, 1.1) * pow(st, 3.5) * 3.0 * smoothstep(0.0, 0.7, r) + vec3(0.8, 0.95, 1.0) * exp(-r * r * 16.0) * 0.9) * in1;
        }
        o = vec4(col * (1.0 - smoothstep(1.9, 2.6, r)), max(in1, exp(-max(x, 0.0) * 1.8) * 0.55 * (1.0 - smoothstep(1.7, 2.5, r))));
        return;
    }
    if (kind > 5.5) {                        // a comet: a lump of ice in its own light
        float r = length(p); vec2 back = -v_tear; float al2 = dot(p, back);
        float n = texture(u_noise, p * 0.22 + seed + u_time * 0.05).r;          // even: one star is one kind, and every pixel of it takes this way
        float body = 1.0 - smoothstep(0.86 + n * 0.16, 0.96 + n * 0.16, r);
        vec3 ice = mix(vec3(0.20, 0.42, 0.62), vec3(1.0), smoothstep(0.4, 0.8, n + 0.25 * (1.0 - r))) * (0.65 + 0.9 * max(-al2, 0.0));
        float coma = exp(-max(r - 0.9, 0.0) * 2.6) * 0.75 + exp(-length(p - back * max(al2, 0.0)) * 2.4) * exp(-max(al2, 0.0) * 0.8) * 0.6;
        coma *= 1.0 - smoothstep(1.7, 2.6, r);
        o = vec4(ice * body * 1.2 + v_color * coma * (1.0 - body) * 1.3, body);
        return;
    }
    float ghost = kind < 0.46 ? kind / 0.45 : 0.0;       // 0 solid, 1 all but gone
    float d0 = max(length(p), 1e-4), fr = fine(d0, px);
    vec2 dir = p / d0;
    float al = dot(dir, v_tear);
    float ang = atan(dir.y, dir.x);
    // Roche shape: a point toward you, pinched sides
    float reach = kind > 1.5 && kind < 2.5 ? 0.36 : 1.0;
    float lobe = pow(max(al, 0.0), mix(26.0, 14.0, reach)) * 0.95 * reach + pow(max(al, 0.0), 3.0) * 0.20 * reach - 0.10 * reach * (1.0 - al * al);
    float boil = around(vec2(ang * 0.4775 + seed, u_time * 0.05 + seed * 3.0), 1.585, fr).r - 0.5;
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
    float edge = (abs(dir.x) * pix.x + abs(dir.y) * pix.y) / R * 1.2 + 0.004;
    if (d < 1.0 + edge * 3.0) {          // a little further than it covers: whatever goes wrong on the border of this branch counts for nothing
        vec2 n2 = p / R;
        float z = sqrt(max(0.0, 1.0 - dot(n2, n2)));
        vec2 s = n2 / (0.55 + z) * mix(0.26, 0.48, giant);
        s += vec2(seed, seed * 1.7) + vec2(t * 0.012, t * 0.004);
        vec4 a = texture(u_noise, s + vec2(0.0, t * 0.010));          // even: only pixels past the cover can disagree, and those are thrown away
        vec4 b = texture(u_noise, s * 2.3 + (a.rb - 0.5) * 0.30 - vec2(t * 0.022, 0.0));          // even: as above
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
            col += hot * pow(max(al, 0.0), mix(20.0, 8.0, reach)) * tear * 2.4 * smoothstep(0.0, 1.0, d) * (0.6 + 0.8 * plasma) * reach;          // born at the skin, not in the middle, or a wedge would show
        }
        cover = 1.0 - smoothstep(1.0 - edge, 1.0 + edge, d);
        col *= cover;
    }
    // corona: glow plus slow streamers
    float out1 = max(d - 1.0, 0.0);
    float fade = 1.0 - smoothstep(1.35, 2.55, d0);
    if (cinder < 0.5) {
        float st = around(vec2(ang * 0.3183 * 1.5 + seed, d * 0.10 - t * 0.030), 1.585, fr).r;
        float st2 = around(vec2(ang * 0.3183 * 4.0 - seed, d * 0.22 - t * 0.055), 3.0, fr).g;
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
    if (ghost > 0.001) {                     // only a pearly outline is left of it
        float shell = exp(-pow((d - 0.96) * 9.0, 2.0));
        vec3 film = 0.5 + 0.5 * cos(d * 9.0 + ang * 2.0 + u_time * 1.4 + vec3(0.0, 2.1, 4.2));
        float k = 1.0 - ghost; k *= k;
        col = col * k + (base * 0.4 + film * 0.35) * shell * ghost * 0.42;
        cover *= k;
    }
    o = vec4(col, cover);
}
