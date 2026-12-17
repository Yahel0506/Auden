"""Bakes res/raw/splash_{light,dark}_fast.mp4 out of splash_{light,dark}.mp4: the same frames, their time redistributed
non-linearly (anchors below, from the splash spec) so the sphere and the geometry keep their pace and the reflections over
the glass icon run fast. Needs ffmpeg with libopenh264. Run from anywhere: python3 tools/splash/bake_splash.py"""
import subprocess, shutil, os, sys, math
RAW=os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "res", "raw")
# Output time (ms) -> source (file) time (s) anchors from the spec.
A=[(0,0.12),(120,0.25),(250,0.36),(480,1.10),(580,1.26)]
END_MS=580
# Piecewise speeds (source s per output s), then smoothed so the changes of speed are gradual.
seg=[]
for (t0,f0),(t1,f1) in zip(A,A[1:]):
    seg.append((t0,t1,(f1-f0)/((t1-t0)/1000)))
def raw_speed(tms):
    for t0,t1,v in seg:
        if t0<=tms<t1: return v
    return seg[-1][2]
W=70  # ms of smoothing window
def speed(tms):
    n=29; tot=0
    for i in range(n):
        tot+=raw_speed(min(max(tms+(i/(n-1)-0.5)*W,0),END_MS-1e-6))
    return tot/n
# integrate
dt=0.25
f=0.12; ts=[]; fs=[]
t=0
while t<=END_MS+1e-9:
    ts.append(t); fs.append(f)
    f+=speed(t)*dt/1000; t+=dt
scale=(1.26-0.12)/(fs[-1]-0.12)
fs=[0.12+(x-0.12)*scale for x in fs]
def f_at(tms):
    i=min(int(tms/dt),len(fs)-1); return fs[i]
frames=[]
k=0
while True:
    tms=k*1000/60
    if tms>END_MS+1e-6: break
    frames.append(round(f_at(tms)*60)); k+=1
print("frames", len(frames), frames)
for name in ("light","dark"):
    d=f"src_{name}"; o=f"out_{name}"
    shutil.rmtree(d,ignore_errors=True); shutil.rmtree(o,ignore_errors=True); os.makedirs(d); os.makedirs(o)
    subprocess.check_call(["ffmpeg","-v","error","-y","-i",f"{RAW}/splash_{name}.mp4","-start_number","0",f"{d}/s_%03d.png"])
    for i,idx in enumerate(frames):
        shutil.copy(f"{d}/s_{idx:03d}.png", f"{o}/f_{i:03d}.png")
    subprocess.check_call(["ffmpeg","-v","error","-y","-framerate","60","-i",f"{o}/f_%03d.png","-c:v","libopenh264","-b:v","16M","-allow_skip_frames","0","-pix_fmt","yuv420p","-an","-movflags","+faststart",os.path.join(RAW, f"splash_{name}_fast.mp4")])
    print(name, os.path.getsize(os.path.join(RAW, f"splash_{name}_fast.mp4")))
