#!/usr/bin/env python3
"""Reads every shader and looks for a mistake that only some phones show.

A phone draws four pixels at a time and takes the difference between them to know how sharp a texture or an edge must be there.
Once a shader has left early for one of the four, or stands inside a branch that not all four enter, that difference is undefined:
desktop cards still give a good number, many phones give a wild one, and broken lines of bright dots appear (build 8 had them).
So: no fwidth, dFdx, dFdy or plain texture() after a return or discard that depends on the pixel, nor inside such a branch.
textureLod() is always fine. A line may carry `// even:` with the reason why all pixels agree there."""
import re, sys, glob, os

WILD = re.compile(r'\b(fwidth|dFdx|dFdy|texture)\s*\(')
def body(src):
    src = re.sub(r'/\*.*?\*/', lambda m: '\n' * m.group(0).count('\n'), src, flags=re.S); return src

def check(path):
    bad = []; src = body(open(path).read()); lines = src.split('\n')
    uniforms = set(re.findall(r'\buniform\s+\w+\s+(\w+)', src))
    depth = 0; left = None; stack = []          # stack: (depth, does the condition depend on the pixel)
    funcs = re.split(r'(?m)^(?=\w[\w ]*\([^;]*\)\s*\{)', src); line = 1
    for f in funcs:
        left = None; depth = 0; stack = []
        for raw in f.split('\n'):
            code = raw.split('//')[0]; ok = '// even:' in raw
            # conditions made of uniforms and numbers are the same for every pixel
            for m in re.finditer(r'\bif\s*\(|\{|\}|\breturn\b|\bdiscard\b|\b(?:fwidth|dFdx|dFdy|texture)\s*\(', code):
                t = m.group(0)
                if t.startswith('if'):
                    i = m.end(); n = 1; j = i
                    while j < len(code) and n: n += (code[j] == '(') - (code[j] == ')'); j += 1
                    names = set(re.findall(r'[A-Za-z_]\w*', code[i:j - 1])) - uniforms - {'x', 'y', 'z', 'w', 'r', 'g', 'b', 'a', 'abs', 'max', 'min', 'i', 'k'}
                    pend = bool(names); rest = code[j:].lstrip(); stack.append([depth, pend, rest.startswith('{')])
                    if not rest.startswith('{'):          # a single statement up to the ;
                        stmt = rest.split(';')[0]
                        if pend and not ok and WILD.search(stmt): bad.append((line, 'inside a branch', raw.strip()[:110]))
                        if pend and not ok and re.search(r'\b(return|discard)\b', stmt): left = line
                        stack.pop()
                elif t == '{': depth += 1
                elif t == '}':
                    depth -= 1
                    while stack and stack[-1][0] >= depth: stack.pop()
                elif t in ('return', 'discard'):
                    if any(s[1] for s in stack) and not ok: left = line
                elif not ok:
                    if left is not None and left != line: bad.append((line, f'after leaving early in line {left}', raw.strip()[:110]))
                    elif any(s[1] for s in stack): bad.append((line, 'inside a branch', raw.strip()[:110]))
            line += 1
        line -= 1
    return bad

if __name__ == '__main__':
    root = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', 'assets', 'shaders')
    files = sorted(glob.glob(os.path.join(root, '*.frag'))); n = 0
    for p in files:
        for l, why, t in sorted(set(check(p))): n += 1; print(f'{os.path.basename(p)}:{l}: {why}: {t}')
    print(f'{len(files)} shaders, {n} places to look at'); sys.exit(1 if n else 0)
