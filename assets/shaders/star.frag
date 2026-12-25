in vec2 v_d; flat in vec3 v_col; flat in float v_r2;
out vec4 o;
void main() { o = vec4(v_col * max(0.0, v_r2 / (dot(v_d, v_d) + v_r2 * 0.22) - 0.05), 0.0); }
