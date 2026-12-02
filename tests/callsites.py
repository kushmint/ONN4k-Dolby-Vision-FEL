# callsites.py <objdump -dr output>: list the call sites of each function (used to find VSYNC_WR_DV_REG callers)
import re,sys
L=open(sys.argv[1]).read().splitlines()
ins=[];func=None
for l in L:
    m=re.search(r'R_AARCH64_CALL26\s+(\S+)',l)
    if m and ins: ins[-1][3]=m.group(1); continue
    m=re.match(r'^([0-9a-f]+) <(.+)>:',l)
    if m: func=m.group(2); continue
    m=re.match(r'^\s+([0-9a-f]+):\s+(.*)$',l)
    if m: ins.append([int(m.group(1),16),m.group(2).strip(),func,None])
def w0_of(i):
    parts=[]
    for j in range(i-1,max(i-14,-1),-1):
        t=ins[j][1]
        if ins[j][3] or re.match(r'(ret|b|cbz|cbnz|tbz|tbnz|b\.\w+)\b',t): break
        if re.match(r'(mov|movk|orr|add|sub|ldr|ldrsw|ldur)\s+[wx]0,',t):
            parts.append(t)
            if re.match(r'(mov|ldr|ldrsw|ldur)\s',t): break
    return ' ; '.join(reversed(parts))
for i,(a,t,f,rel) in enumerate(ins):
    if rel==sys.argv[2]: print(hex(a),(f or '').split('+')[0],'|',w0_of(i))
