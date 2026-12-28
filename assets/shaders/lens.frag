// Bends light. Shock waves push it, and near you a real black hole traces it:
// each pixel's ray goes its curved way, may cross the glowing disk, may never come back.
in vec2 v_uv;
out vec4 o;
uniform sampler2D u_scene;
uniform sampler2D u_noise;
uniform highp sampler2D u_ways;   // where each ray crosses which direction, see Rays
uniform highp sampler2D u_ends;   // and where it ends
uniform vec2 u_view;      // world size of the screen
uniform vec2 u_you;       // your place on screen, world units from the centre
uniform float u_rs;       // horizon radius in world units (0 when there is none)
uniform float u_bend;     // how deep the background lies behind the hole
uniform float u_disk;     // brightness of the disk
uniform vec3 u_color;
uniform vec3 u_normal;    // axis of the disk
uniform float u_time;
uniform vec3 u_side1, u_side2;      // two directions inside the disk
uniform float u_fine;     // how many points of the noise one pixel covers, one radius out
uniform vec4 u_well[3];    // rogue holes: x, y, radius, 1 when there is one
uniform vec4 u_shock[4];  // x, y, radius, strength (world units)

const float KNEE = 0.15;
vec3 diskLight(vec3 h, float r, vec3 rayDir) {
    float inner = 2.2, outer = 8.4;
    float x = (r - inner) / (outer - inner);
    if (x < 0.0 || x > 1.0) return vec3(0.0);
    // angle inside the disk plane
    float a = atan(dot(h, u_side2), dot(h, u_side1)) * 0.159155;
    float lod = clamp(log2(u_fine / r), 0.0, 5.0);          // worked out: rays next to each other take different ways, so their difference says nothing
    // the inside turns faster than the outside, and one picture of the fire would be wound up finer than a pixel within a minute.
    // So there are two, each starts unwound again every few seconds, and one fades in while the other fades out
    float n1 = 0.0, n2 = 0.0, sum = 0.0, turn = 1.15 / pow(r * 0.42, 1.5);
    for (int k = 0; k < 2; k++) {
        float ph = fract(u_time / 7.0 + 0.5 * float(k)), w = 1.0 - abs(2.0 * ph - 1.0), spin = (ph - 0.5) * 7.0 * turn, own = 0.37 * float(k) + 0.21 * mod(floor(u_time / 7.0 + 0.5 * float(k)), 16.0);
        n1 += w * (textureLod(u_noise, vec2(a * 2.0 + spin * 0.5 + own, r * 0.085), max(lod - 1.0, 0.0)).r - 0.5);
        n2 += w * (textureLod(u_noise, vec2(a * 4.0 + spin * 0.9 + own, r * 0.30 + 0.3), lod).g - 0.5);
        sum += w * w;
    }
    sum = inversesqrt(sum); n1 = clamp(0.5 + n1 * sum, 0.0, 1.0); n2 = clamp(0.5 + n2 * sum, 0.0, 1.0);          // as rich in the middle of the change as at its ends
    float rings = 0.55 + 0.45 * sin(r * 7.5 + n1 * 5.0);
    float dens = (0.30 + 1.25 * n1 * n1 + 1.5 * pow(n2, 3.0)) * (0.65 + 0.35 * rings);
    dens *= smoothstep(0.0, 0.07, x) * pow(1.0 - x, 1.5);
    // one side races toward you and burns brighter
    vec3 vel = normalize(cross(u_normal, h)) * 0.52 / sqrt(r * 0.42);
    float dop = 1.0 / (1.0 + dot(vel, rayDir) * 1.35);
    float hot = pow(1.0 - x, 2.4);
    vec3 c = mix(u_color * u_color * 1.2 + u_color * 0.15, mix(u_color, vec3(1.0, 0.84, 0.62), 0.55), clamp(hot * 1.1, 0.0, 1.0));
    c = mix(c, vec3(0.85, 0.93, 1.0), clamp((dop - 1.15) * 0.9, 0.0, 0.7) * hot);
    // the side that races toward you may blind, but not so much that its fire drowns in white: the glow is held back, the pattern in it is not
    float glow = dop * dop * dop * (0.9 + 2.3 * hot);
    return c * dens * glow / (1.0 + KNEE * max(glow - 1.6, 0.0));
}

void main() {
    vec2 w = (v_uv - 0.5) * u_view;
    vec2 off = vec2(0.0);
    float ca = 0.0;
    for (int i = 0; i < 4; i++) {
        vec4 s = u_shock[i];
        if (s.w <= 0.001) continue;
        vec2 d = w - s.xy; float r = length(d) + 1e-3;
        float x = (r - s.z) / (0.55 + s.z * 0.16);
        float b = exp(-x * x) * s.w;
        off -= d / r * b * (x * 0.9 + 0.55);
        ca += b;
    }
    for (int i = 0; i < 3; i++) {
        vec4 s = u_well[i];
        if (s.w <= 0.001) break;
        vec2 d = w - s.xy; float r = length(d) + 1e-3, far = r / s.z;
        off -= d / r * s.z * 2.3 / max(far, 1.0) * smoothstep(0.95, 1.5, far) * (1.0 - smoothstep(4.0, 9.0, far));
    }
    vec3 light = vec3(0.0);
    float through = 1.0;
    if (u_rs > 0.001) {
        vec2 d = w - u_you;
        float b = length(d) / u_rs;
        vec2 dir = d / (length(d) + 1e-4);
        // far field: every ray leans a little toward the hole
        float weak = u_bend * 2.0 / max(b, 1.2) * (1.0 - smoothstep(9.0, 26.0, b));
        vec2 bend = -dir * weak * u_rs;
        if (b < 10.0) {
            // the way of every ray is known beforehand: it stays in the plane of the hole, the pixel and you, and crosses the disk where that plane meets it
            float away = b - 2.598, t = 0.5 + 0.5 * sign(away) * pow(abs(away) / (away < 0.0 ? 2.598 : 7.402), 0.4);
            float turn = atan(-dot(u_normal.xy, dir) / u_normal.z); if (turn > atan(11.0 / b)) turn -= 3.14159265;
            for (int i = 0; i < 2; i++) {          // the light of later turns is a line thinner than a pixel, and only glitters
                vec3 q = textureLod(u_ways, vec2(t, (turn + 5.5) / 7.1), 0.0).xyz; float r = 1.0 / q.x;
                vec3 e = diskLight(vec3(dir * cos(turn), sin(turn)) * r, r, normalize(vec3(dir * q.y, q.z))) * u_disk;
                if (i > 0) e *= smoothstep(2.62, 3.0, b);          // so close to the shadow the light of a second turn is thinner than a pixel and only leaves beads: the ring drawn below stands for it
                light += e * through;
                through *= 1.0 - clamp(dot(e, vec3(0.33)) * 0.55, 0.0, 0.88);
                turn -= 3.14159265;
            }
            vec4 end = textureLod(u_ends, vec2(t, 0.5), 0.0);
            if (end.w > 0.5) through = 0.0;
            else {
                vec2 ex = dir * (end.x + end.z * max(end.y + 9.0 + max(u_bend - 3.0, 0.5), 0.0) - b) * u_rs;          // measured from one plane for every ray, or the sky behind would break
                float pb = u_fine * 1.5708 / NOISE;
                through *= smoothstep(2.598, 2.598 + 2.0 * pb, b);          // the rim of the shadow, soft over two pixels
                bend = mix(ex, bend, smoothstep(6.0, 10.0, b));
            }
            // the photon ring
            float ring = exp(-pow((b - 2.63) * 9.0, 2.0));
            light += mix(u_color, vec3(1.0, 0.92, 0.82), 0.65) * ring * 1.3 * u_disk;
        }
        off += bend;
    }
    vec2 uv = v_uv + off / u_view;
    // mirror at the edges so bent light always finds sky
    uv = 1.0 - abs(1.0 - abs(uv));
    vec3 c;
    if (ca > 0.02) {
        vec2 k = off / u_view * 0.18 * min(ca, 1.0);
        int n = clamp(int(length(k * vec2(textureSize(u_scene, 0))) * 0.8) + 3, 3, 9); float half1 = float(n - 1) * 0.5 + 0.001;          // as many looks as the smear is long
        float j = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
        vec3 sum = vec3(0.0); c = vec3(0.0);
        for (int i = 0; i < n; i++) { float q = (float(i) + j) / half1 - 1.0; vec3 w = clamp(vec3(0.5 + q, 1.0 - abs(q) * 1.1, 0.5 - q), 0.0, 1.0); w *= w; c += textureLod(u_scene, uv + k * q, 0.0).rgb * w; sum += w; }
        c /= sum;
    } else c = texture(u_scene, uv).rgb;
    o = vec4(c * through + light, 1.0);
}
