in vec2 a_pos; in vec4 a_box; in vec4 a_fill; in vec4 a_line; in vec4 a_style;  // box: local x, y, half w, half h; style: corner, line width, glow, shine
uniform vec2 u_screen;
out vec4 v_box; out vec4 v_fill; out vec4 v_line; flat out vec4 v_style;
void main() { v_box = a_box; v_fill = a_fill; v_line = a_line; v_style = a_style; gl_Position = vec4(a_pos / u_screen * 2.0 - 1.0, 0.0, 1.0); }
