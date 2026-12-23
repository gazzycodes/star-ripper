in vec2 a_pos; in vec2 a_uv; in vec4 a_color;
uniform vec4 u_map;   // scale x, y, offset x, y
out vec2 v_uv; out vec4 v_color;
void main() { v_uv = a_uv; v_color = a_color; gl_Position = vec4(a_pos * u_map.xy + u_map.zw, 0.0, 1.0); }
