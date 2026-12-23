in vec2 v_uv; flat in vec4 v_b; in vec3 v_c; flat in float v_ratio;
out vec4 o;
uniform sampler2D u_noise;
uniform float u_time;
void main() {
    float r2 = dot(v_uv, v_uv);
    if (r2 > 1.0) discard;
    float kind = v_b.y;
    float w = 1.0 - r2;
    if (kind < 0.5) {                       // spark: hot middle, coloured edge
        float g = w * w;
        float core = exp(-r2 * 14.0);
        o = vec4((v_c * g * 0.75 + mix(v_c, vec3(1.0), 0.75) * core * 1.4) * v_b.w, 0.0);
    } else if (kind < 1.5) {                // cloud left behind by a dead star
        vec4 n = texture(u_noise, v_uv * 0.17 + v_b.z + vec2(u_time * 0.008, 0.0));
        vec4 m = texture(u_noise, v_uv * 0.41 - v_b.z + (n.rb - 0.5) * 0.3);
        float g = w * w * smoothstep(0.25, 0.85, n.r * 0.6 + m.r * 0.4);
        o = vec4(v_c * (g + pow(m.g, 5.0) * w * w * 1.2) * v_b.w, 0.0);
    } else if (kind < 2.5) {                // blast ring
        float r = sqrt(r2);
        float a = atan(v_uv.y, v_uv.x) * 0.15915;
        float n = texture(u_noise, vec2(a * 3.0 + v_b.z, r * 0.12)).g;
        float n2 = texture(u_noise, vec2(a * 7.0 - v_b.z, r * 0.3)).r;
        float ring = exp(-pow((r - 0.90) * 26.0, 2.0)) * 1.3 + smoothstep(0.25, 0.92, r) * (1.0 - smoothstep(0.90, 0.99, r)) * pow(n, 2.5) * 1.1;
        o = vec4(mix(v_c, vec3(1.0), ring * 0.35) * ring * (0.35 + n2) * v_b.w, 0.0);
    } else if (kind < 3.5) {                // flash with four glints
        float g = pow(w, 3.0) * 0.30 + exp(-r2 * 40.0) * 2.0;
        vec2 q = abs(v_uv);
        float gl = (exp(-q.y * 60.0) * exp(-q.x * 3.4) + exp(-q.x * 60.0) * exp(-q.y * 3.4)) * w;
        o = vec4((mix(v_c, vec3(1.0), 0.45) * g + v_c * gl * 1.3) * v_b.w, 0.0);
    } else {                                // aim ring around the star a press would grab
        float r = sqrt(r2);
        float a = atan(v_uv.y, v_uv.x) * 0.15915 + 0.5;
        float dash = smoothstep(0.46, 0.50, abs(fract(a * 12.0 + u_time * 0.25) - 0.5) + 0.22);
        float ring = 1.0 - smoothstep(0.0, 1.0, abs(r - 0.94) / v_b.z);
        o = vec4(v_c * ring * dash * v_b.w, 0.0);
    }
}
