import os,re,ast,ctypes as ct,pathlib
os.environ.update(PYOPENGL_PLATFORM="egl",EGL_PLATFORM="surfaceless")
from OpenGL.EGL import *
from OpenGL.GL import *
from OpenGL.GL.shaders import compileShader,compileProgram
display=eglGetDisplay(EGL_DEFAULT_DISPLAY)
eglInitialize(display,None,None)
eglBindAPI(EGL_OPENGL_ES_API)
spec=(EGLint*9)(EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_NONE)
configs=(EGLConfig*1)()
count=EGLint()
eglChooseConfig(display,spec,configs,1,count)
ctx=eglCreateContext(display,configs[0],EGL_NO_CONTEXT,(EGLint*3)(EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE))
surface=eglCreatePbufferSurface(display,configs[0],(EGLint*5)(EGL_WIDTH,4,EGL_HEIGHT,4,EGL_NONE))
eglMakeCurrent(display,surface,surface,ctx)
print(glGetString(GL_VERSION))
src=pathlib.Path('app/src/main/java/studio/pulse/SurfaceExport.java').read_text()
def shader(name):
 return ''.join(ast.literal_eval(s) for s in re.findall(r'"(?:[^"\\]|\\.)*"',re.search(name+r'\s*=\s*(.*?);\s*\n',src,re.S)[1]))
v=shader('VERTEX')
f=shader('FRAGMENT')
def link(f):
 p=compileProgram(compileShader(v,GL_VERTEX_SHADER),compileShader(f,GL_FRAGMENT_SHADER),validate=False)
 glUseProgram(p)
 return p
p=link(f);print("OES shader linked",p)
p=link(f.split('\n')[-1].replace('samplerExternalOES','sampler2D'))
u=lambda s:glGetUniformLocation(p,s)
glUniform1i(u('movie'),0);glUniform1i(u('caption'),1)
glUniform4f(u('rowR'),1,0,0,0)
glUniform4f(u('rowG'),0,1,0,0)
glUniform4f(u('rowB'),0,0,1,0)
glUniform4f(u('frame'),1,1,0,0)
glUniformMatrix4fv(u('st'),1,False,(ct.c_float*16)(1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1))
buf=(ct.c_float*8)(-1,-1,1,-1,-1,1,1,1)
attr=glGetAttribLocation(p,'p')
glVertexAttribPointer(attr,2,GL_FLOAT,False,0,buf);glEnableVertexAttribArray(attr)
for i,pixel in enumerate([(10,25,40,255),(100,80,40,255)]):
 glActiveTexture(GL_TEXTURE0+i);glBindTexture(GL_TEXTURE_2D,int(glGenTextures(1)))
 glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST)
 glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,1,1,0,GL_RGBA,GL_UNSIGNED_BYTE,bytes(pixel))
for mode,want in enumerate([(10,25,40),(100,80,40),(245,230,215)]):
 glUniform1i(u('mode'),mode)
 glDrawArrays(GL_TRIANGLE_STRIP,0,4)
 rgb=tuple(glReadPixels(1,1,1,1,GL_RGBA,GL_UNSIGNED_BYTE)[:3])
 print(mode,rgb)
 assert all(abs(a-b)<=1 for a,b in zip(want,rgb))

# Color grading must also affect the source of inverted captions.
glUniform4f(u('grade'),20/255,0,0,0)
for mode,want in [(0,(30,45,60)),(1,(100,80,40)),(2,(225,210,195))]:
 glUniform1i(u('mode'),mode)
 glDrawArrays(GL_TRIANGLE_STRIP,0,4)
 rgb=tuple(glReadPixels(1,1,1,1,GL_RGBA,GL_UNSIGNED_BYTE)[:3])
 print("grade",mode,rgb)
 assert all(abs(a-b)<=1 for a,b in zip(want,rgb))

# The encoder surface is RGB. Verify actual compositing across mask opacities.
glUniform4f(u('grade'),0,0,0,0)
glActiveTexture(GL_TEXTURE1)
glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA)
for alpha in [0,64,127,166,179,191,255]:
 glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,1,1,0,GL_RGBA,GL_UNSIGNED_BYTE,bytes([0,0,0,alpha]))
 glDisable(GL_BLEND)
 glUniform1i(u('mode'),0);glDrawArrays(GL_TRIANGLE_STRIP,0,4)
 glEnable(GL_BLEND)
 glUniform1i(u('mode'),2);glDrawArrays(GL_TRIANGLE_STRIP,0,4)
 rgb=tuple(glReadPixels(1,1,1,1,GL_RGBA,GL_UNSIGNED_BYTE)[:3])
 expected=[round(a+(255-2*a)*alpha/255) for a in (10,25,40)]
 print("mask",alpha,rgb)
 assert all(abs(a-b)<=1 for a,b in zip(rgb,expected))

glDisable(GL_BLEND)
glActiveTexture(GL_TEXTURE0)
glUniform1i(u('mode'),0)
glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST)
glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,2,2,0,GL_RGBA,GL_UNSIGNED_BYTE,bytes([10,0,0,255,20,0,0,255,30,0,0,255,40,0,0,255]))
def pixel():
 glDrawArrays(GL_TRIANGLE_STRIP,0,4)
 return tuple(glReadPixels(0,0,1,1,GL_RGBA,GL_UNSIGNED_BYTE)[:3])
for x,y,want in [(1,1,10),(-1,1,20),(1,-1,30),(-1,-1,40)]:
 glUniform4f(u('frame'),x,y,0,0)
 assert pixel()==(want,0,0)
glUniform4f(u('frame'),.5,.5,.25,.25)
assert pixel()==(40,0,0)
glUniform1f(u('edge'),1)
assert 0<pixel()[0]<40
glUniform1f(u('edge'),0)
glUniform4f(u('rowR'),-1,0,0,1)
glUniform4f(u('rowG'),0,-1,0,1)
glUniform4f(u('rowB'),0,0,-1,1)
assert pixel()==(215,255,255)
print('Frame, flips, negative and vignette passed')
