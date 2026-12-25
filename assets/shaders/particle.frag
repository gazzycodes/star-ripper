in vec2 v_uv; flat in vec4 v_b; in vec3 v_c; flat in float v_ratio;
out vec4 o;
uniform sampler2D u_noise;
uniform float u_time;
uniform float u_over;    // 1 when drawn on the finished picture: a dark band under each ring keeps it readable on white fire
// Reads the noise round a circle. The angle jumps once per turn, and there a phone would guess a far too coarse picture and leave a seam: so the size of a pixel is worked out, never guessed.
vec4 around(vec2 uv, float turns, float r, float px) { return textureLod(u_noise, uv, clamp(log2(NOISE * turns * px / (6.2832 * max(r, 0.02))), 0.0, 5.0)); }
void main() {
    float r2 = dot(v_uv, v_uv), px = max(length(vec2(dFdx(v_uv.x), dFdy(v_uv.x))), length(vec2(dFdx(v_uv.y), dFdy(v_uv.y))));          // before anything leaves, see around()
    float kind = v_b.y;
    float w = max(0.0, 1.0 - r2);
    if (kind < 0.5) {                       // spark: hot middle, coloured edge
        float g = w * w;
        float core = exp(-r2 * 14.0);
        o = vec4((v_c * g * 0.75 + mix(v_c, vec3(1.0), 0.75) * core * 1.4) * v_b.w, 0.0);
    } else if (kind < 1.5) {                // cloud left behind by a dead star
        vec4 n = texture(u_noise, v_uv * 0.17 + v_b.z + vec2(u_time * 0.008, 0.0));          // even: one particle is one kind
        vec4 m = texture(u_noise, v_uv * 0.41 - v_b.z + (n.rb - 0.5) * 0.3);          // even: as above
        float g = w * w * smoothstep(0.25, 0.85, n.r * 0.6 + m.r * 0.4);
        o = vec4(v_c * (g + pow(m.g, 5.0) * w * w * 1.2) * v_b.w, 0.0);
    } else if (kind < 2.5) {                // blast ring
        float r = sqrt(r2);
        float a = atan(v_uv.y, v_uv.x) * 0.15915;
        float n = around(vec2(a * 3.0 + v_b.z, r * 0.12), 3.0, r, px).g;
        float n2 = around(vec2(a * 7.0 - v_b.z, r * 0.3), 7.0, r, px).r;
        float ring = exp(-pow((r - 0.90) * 26.0, 2.0)) * 1.3 + smoothstep(0.25, 0.92, r) * (1.0 - smoothstep(0.90, 0.99, r)) * pow(n, 2.5) * 1.1;
        o = vec4(mix(v_c, vec3(1.0), ring * 0.35) * ring * (0.35 + n2) * v_b.w, 0.0);
    } else if (kind < 3.5) {                // flash with four glints
        float g = pow(w, 3.0) * 0.30 + exp(-r2 * 40.0) * 2.0;
        vec2 q = abs(v_uv);
        float gl = (exp(-q.y * 60.0) * exp(-q.x * 3.4) + exp(-q.x * 60.0) * exp(-q.y * 3.4)) * w;
        o = vec4((mix(v_c, vec3(1.0), 0.45) * g + v_c * gl * 1.3) * v_b.w, 0.0);
    } else if (kind > 5.5) {                // a star that will blow up: red heat that grows from the star until it fills the toothed circle. Nothing closes here, so it never looks like the ring that says let go
        float r = sqrt(r2);
        float a = atan(v_uv.y, v_uv.x) * 0.15915;
        float fill = v_b.z;
        float n = around(vec2(a * 4.0 + u_time * 0.05, r * 0.5 - u_time * 0.25), 4.0, r, px).g;
        float front = fill - 0.05 * n;
        float inside = 1.0 - smoothstep(front - 0.02, front, r);
        float edge = exp(-pow((r - front + 0.02) * 22.0, 2.0));
        float pa = px * 30.0 / (6.2832 * r);          // one pixel, measured in teeth
        float teeth = (1.0 - smoothstep(0.27 - pa, 0.27 + pa, abs(fract(a * 30.0) - 0.5))) * smoothstep(0.905 - px, 0.905 + px, r) * (1.0 - smoothstep(0.990 - px, 0.990 + px, r));
        float line = smoothstep(0.887 - px, 0.887 + px, r) * (1.0 - smoothstep(0.902 - px, 0.902 + px, r));
        float body = inside * (0.10 + 0.34 * n * smoothstep(0.1, 1.0, r / max(front, 0.05)));
        o = vec4(v_c * (body + edge * 0.8 + max(teeth, line)) * v_b.w, 0.0);
        if (u_over > 0.5) { float k = clamp(body * 0.9 + edge * 0.75 + max(teeth, line) * 0.95, 0.0, 1.0) * min(v_b.w, 1.0); o = vec4(min(v_c, vec3(1.0)) * k, k); }
    } else if (kind > 4.5) {                // a clean ring with a soft halo: the timing rings and the shells of a giant
        float d = abs(sqrt(r2) - 0.90);
        float ring = 1.0 - smoothstep(0.35, 1.0, d / v_b.z);
        float halo = exp(-d * d / (v_b.z * v_b.z * 9.0)) * 0.22;
        float edge = smoothstep(0.0, 0.04, 1.0 - r2);
        o = vec4(v_c * (ring + halo) * v_b.w * edge, 0.0);
        if (u_over > 0.5) {
            float k = min(v_b.w, 1.0) * edge;
            float band = 1.0 - smoothstep(1.0, 2.4, d / v_b.z);
            o = vec4(min(v_c, vec3(1.0)) * ring * k, max(ring, band * 0.62) * k);
        }
    } else {                                // aim ring around the star a press would grab
        float r = sqrt(r2);
        float a = atan(v_uv.y, v_uv.x) * 0.15915 + 0.5;
        float dash = smoothstep(0.46, 0.50, abs(fract(a * 12.0 + u_time * 0.25) - 0.5) + 0.22);
        float ring = 1.0 - smoothstep(0.0, 1.0, abs(r - 0.94) / v_b.z);
        o = vec4(v_c * ring * dash * v_b.w, 0.0);
        if (u_over > 0.5) o = vec4(min(v_c, vec3(1.0)) * ring * dash, max(ring, (1.0 - smoothstep(0.8, 2.0, abs(r - 0.94) / v_b.z)) * 0.5) * dash) * min(v_b.w, 1.0);
    }
    if (r2 > 1.0) o = vec4(0.0);          // adds nothing and covers nothing outside the circle
}
