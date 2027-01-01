package studio.pulse;

import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;

import android.graphics.*;
import android.media.*;
import android.opengl.*;
import android.os.*;
import android.view.Surface;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;

// Decoder texture -> GLES compositing -> timestamped AVC input surface.
// No CPU readback or per-pixel conversion of the source video.
final class SurfaceExport implements AutoCloseable {
  static final String VERTEX =
      "attribute vec2 p; uniform mat4 st;uniform vec4 frame; varying vec2 videoUV; varying vec2"
          + " textUV; void main(){ vec2 uv=p*.5+.5;"
          + " videoUV=(st*vec4((uv-.5)*frame.xy+.5+frame.zw,0.,1.)).xy; textUV=vec2(uv.x,1.-uv.y);"
          + " gl_Position=vec4(p,0.,1.); }";
  static final String FRAGMENT =
      "#extension GL_OES_EGL_image_external : require\n"
          + "precision highp float; varying vec2 videoUV; varying vec2 textUV; uniform"
          + " samplerExternalOES movie; uniform sampler2D caption; uniform int mode;uniform vec4"
          + " grade;uniform vec4 move;uniform float fringe;uniform vec4 rowR,rowG,rowB;uniform"
          + " float edge;vec3 adjust(vec3 col){float luma=dot(col,vec3(.213,.715,.072));vec3"
          + " rgb=mix(vec3(luma),col,1.+grade.z);vec4"
          + " v=vec4((rgb-128./255.)*(1.+grade.y)+128./255.+grade.x+vec3(grade.w,0.,-grade.w),1.);"
          + " float shade=1.-edge*clamp((length(textUV-.5)*1.41421356-.35)/.65,0.,1.);return"
          + " shade*clamp(vec3(dot(rowR,v),dot(rowG,v),dot(rowB,v)),0.,1.);}vec3 sampleVideo(){vec2"
          + " uv=vec2(.5)+(videoUV-vec2(.5)-move.xy)/(1.+move.z);if(move.w==0.&&fringe==0.)return"
          + " adjust(texture2D(movie,uv).rgb);vec3"
          + " r=adjust(texture2D(movie,uv+vec2(move.w,0.)).rgb);vec3"
          + " g=adjust(texture2D(movie,vec2(.5)+(uv-.5)/(1.+fringe)).rgb);vec3"
          + " b=adjust(texture2D(movie,vec2(.5)+(uv-.5-vec2(move.w,0.))/(1.+2.*fringe)).rgb);return"
          + " vec3(r.r,g.g,b.b);}void main(){"
          + " if(mode==0){gl_FragColor=vec4(sampleVideo(),1.);}else{vec4"
          + " t=texture2D(caption,textUV); if(mode==2)t.rgb=(vec3(1.)-sampleVideo())*t.a;"
          + " gl_FragColor=t;} }";
  static final int EXTERNAL = GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
  EGLDisplay display = EGL_NO_DISPLAY;
  EGLContext context = EGL_NO_CONTEXT;
  EGLSurface window = EGL_NO_SURFACE;
  Surface input, output;
  SurfaceTexture image;
  final int[] textures = new int[2];
  final float[] matrix = new float[16];
  final Semaphore available = new Semaphore(0);
  final MediaExtractor extractor = new MediaExtractor();
  final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
  MediaCodec decoder;
  boolean inputDone, outputDone, haveImage, allocated;
  int frameLoc, redLoc, greenLoc, blueLoc, edgeLoc;
  int pending = -1, mode, transform, gradeLocation, moveLocation, fringeLocation;
  Bitmap pixels;
  Canvas canvas;
  Cue cached;
  String cachedText;
  final Editor e;
  final FloatBuffer quad =
      ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();

  SurfaceExport(Editor owner) {
    e = owner;
  }

  static void require(boolean ok, String message) throws IOException {
    if (!ok) throw new IOException(message);
  }

  static int shader(int kind, String source) throws IOException {
    int id = glCreateShader(kind);
    glShaderSource(id, source);
    glCompileShader(id);
    int[] status = {0};
    glGetShaderiv(id, GL_COMPILE_STATUS, status, 0);
    require(status[0] != 0, glGetShaderInfoLog(id));
    return id;
  }

  void start(MediaCodec encoder, int w, int h) throws Exception {
    input = encoder.createInputSurface();
    display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    require(eglInitialize(display, new int[2], 0, new int[2], 0), "EGL unavailable");
    int[] spec = {
      EGL_RED_SIZE,
      8,
      EGL_GREEN_SIZE,
      8,
      EGL_BLUE_SIZE,
      8,
      EGL_ALPHA_SIZE,
      8,
      EGL_RENDERABLE_TYPE,
      EGL_OPENGL_ES2_BIT,
      EGL_SURFACE_TYPE,
      EGL_WINDOW_BIT,
      0x3142,
      1,
      EGL_NONE
    };
    EGLConfig[] configs = new EGLConfig[1];
    int[] count = {0};
    require(
        eglChooseConfig(display, spec, 0, configs, 0, 1, count, 0) && count[0] > 0,
        "No recordable EGL configuration");
    context =
        eglCreateContext(
            display,
            configs[0],
            EGL_NO_CONTEXT,
            new int[] {EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE},
            0);
    window = eglCreateWindowSurface(display, configs[0], input, new int[] {EGL_NONE}, 0);
    require(
        context != EGL_NO_CONTEXT
            && window != EGL_NO_SURFACE
            && eglMakeCurrent(display, window, window, context),
        "Encoder surface unavailable");
    int program = glCreateProgram();
    glAttachShader(program, shader(GL_VERTEX_SHADER, VERTEX));
    glAttachShader(program, shader(GL_FRAGMENT_SHADER, FRAGMENT));
    glLinkProgram(program);
    glGetProgramiv(program, GL_LINK_STATUS, count, 0);
    require(count[0] != 0, glGetProgramInfoLog(program));
    glUseProgram(program);
    glViewport(0, 0, w, h);
    int attr = glGetAttribLocation(program, "p");
    quad.put(new float[] {-1, -1, 1, -1, -1, 1, 1, 1}).position(0);
    glVertexAttribPointer(attr, 2, GL_FLOAT, false, 0, quad);
    glEnableVertexAttribArray(attr);
    glUniform1i(glGetUniformLocation(program, "movie"), 0);
    glUniform1i(glGetUniformLocation(program, "caption"), 1);
    mode = glGetUniformLocation(program, "mode");
    transform = glGetUniformLocation(program, "st");
    frameLoc = glGetUniformLocation(program, "frame");
    redLoc = glGetUniformLocation(program, "rowR");
    greenLoc = glGetUniformLocation(program, "rowG");
    blueLoc = glGetUniformLocation(program, "rowB");
    edgeLoc = glGetUniformLocation(program, "edge");
    gradeLocation = glGetUniformLocation(program, "grade");
    moveLocation = glGetUniformLocation(program, "move");
    fringeLocation = glGetUniformLocation(program, "fringe");
    glGenTextures(2, textures, 0);
    for (int i = 1; i >= 0; i--) {
      int type = i == 0 ? EXTERNAL : GL_TEXTURE_2D;
      glActiveTexture(GL_TEXTURE0 + i);
      glBindTexture(type, textures[i]);
      glTexParameteri(type, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
      glTexParameteri(type, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
      glTexParameteri(type, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
      glTexParameteri(type, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
      if (i == 1) glTexImage2D(type, 0, GL_RGBA, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, null);
    }
    glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
    image = new SurfaceTexture(textures[0]);
    image.setOnFrameAvailableListener(
        s -> available.release(), new Handler(Looper.getMainLooper()));
    output = new Surface(image);
    extractor.setDataSource(e, e.uri, null);
    for (int i = 0; i < extractor.getTrackCount(); i++) {
      MediaFormat f = extractor.getTrackFormat(i);
      String mime = f.getString("mime");
      if (!mime.startsWith("video/")) continue;
      int transfer = f.getInteger("color-transfer", 0);
      require(transfer != 6 && transfer != 7, "Use compatibility mode for HDR");
      extractor.selectTrack(i);
      extractor.seekTo(e.clips.mapUs(e.in * 1000L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
      decoder = MediaCodec.createDecoderByType(mime);
      decoder.configure(f, output, null, 0);
      decoder.start();
      break;
    }
    require(decoder != null, "Missing video track");
    if (!e.cues.isEmpty()) {
      pixels = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
      canvas = new Canvas(pixels);
    }
  }

  void advance(long target) throws Exception {
    long deadline = SystemClock.elapsedRealtime() + 5000;
    while (!outputDone && !e.cancel) {
      if (pending < 0) {
        require(SystemClock.elapsedRealtime() < deadline, "Decoder timeout");
        int i = inputDone ? -1 : decoder.dequeueInputBuffer(0);
        if (i >= 0) {
          ByteBuffer b = decoder.getInputBuffer(i);
          b.clear();
          int n = extractor.readSampleData(b, 0);
          if (n < 0) {
            decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            inputDone = true;
          } else {
            decoder.queueInputBuffer(i, 0, n, extractor.getSampleTime(), 0);
            extractor.advance();
          }
        }
        pending = decoder.dequeueOutputBuffer(info, i >= 0 ? 0 : 3000);
        if (pending < 0) continue;
      }
      if (haveImage && info.presentationTimeUs > target + 500) break;
      outputDone = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
      boolean render = info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0;
      decoder.releaseOutputBuffer(pending, render);
      pending = -1;
      if (render) {
        require(available.tryAcquire(2500, TimeUnit.MILLISECONDS), "No decoder frame");
        glActiveTexture(GL_TEXTURE0);
        image.updateTexImage();
        image.getTransformMatrix(matrix);
        haveImage = true;
      }
    }
    require(haveImage && !e.cancel, "No decoded image");
  }

  long previousSource = -1;

  void draw(long t, long pts) throws Exception {
    long source = e.clips.mapUs(t);
    if (previousSource >= 0 && (source < previousSource || source - previousSource > 500000)) {
      decoder.flush();
      pending = -1;
      inputDone = outputDone = haveImage = false;
      available.drainPermits();
      extractor.seekTo(source, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
    }
    previousSource = source;
    advance(source);
    glActiveTexture(GL_TEXTURE0);
    glBindTexture(EXTERNAL, textures[0]);
    glUniformMatrix4fv(transform, 1, false, matrix, 0);
    int time = (int) (t / 1000);
    if (e.grade.active(time)) {
      int[] v = e.grade.at(time);
      float[] m = Grade.color(v).getArray();
      glUniform4f(redLoc, m[0], m[1], m[2], m[4] / 255);
      glUniform4f(greenLoc, m[5], m[6], m[7], m[9] / 255);
      glUniform4f(blueLoc, m[10], m[11], m[12], m[14] / 255);
      glUniform1f(edgeLoc, v[22] * .01f);
      float crop = v[17] * .01f,
          sx = (v[20] > 0 ? -1 : 1) / (1 + crop),
          sy = (v[21] > 0 ? -1 : 1) / (1 + crop);
      glUniform4f(frameLoc, sx, sy, sx * v[18] * crop * .005f, -sy * v[19] * crop * .005f);
      float shake = v[4] / 1800f;
      float u = (time - e.in) / (float) Math.max(1, e.out - e.in);
      glUniform4f(gradeLocation, v[0] * 1.35f / 255, v[1] / 110f, v[2] / 100f, v[3] * .55f / 255);
      glUniform4f(
          moveLocation,
          (float) Math.sin(time * .053) * shake,
          (float) Math.cos(time * .074) * shake,
          2 * shake + v[11] * u * .008f,
          v[5] * .00035f);
      glUniform1f(fringeLocation, v[6] * .0002f);
    } else {
      glUniform4f(redLoc, 1, 0, 0, 0);
      glUniform4f(greenLoc, 0, 1, 0, 0);
      glUniform4f(blueLoc, 0, 0, 1, 0);
      glUniform4f(frameLoc, 1, 1, 0, 0);
      glUniform1f(edgeLoc, 0);
      glUniform4f(gradeLocation, 0, 0, 0, 0);
      glUniform4f(moveLocation, 0, 0, 0, 0);
      glUniform1f(fringeLocation, 0);
    }
    glDisable(GL_BLEND);
    glUniform1i(mode, 0);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    glEnable(GL_BLEND);
    int ms = (int) (t / 1000);
    for (Cue q : e.cues) {
      String text = q.at(ms);
      if (text.isEmpty()) continue;
      glActiveTexture(GL_TEXTURE1);
      glBindTexture(GL_TEXTURE_2D, textures[1]);
      if (cached != q
          || !text.equals(cachedText)
          || q.animated()
          || q.animation != 0
          || q.parent != null
          || q.motion
          || !q.keys.isEmpty()) {
        pixels.eraseColor(Color.TRANSPARENT);
        Art.draw(canvas, Collections.singletonList(q), ms, null, q.invert);
        if (!allocated) {
          GLUtils.texImage2D(GL_TEXTURE_2D, 0, pixels, 0);
          allocated = true;
        } else GLUtils.texSubImage2D(GL_TEXTURE_2D, 0, 0, 0, pixels);
        cached = q;
        cachedText = text;
      }
      glUniform1i(mode, q.invert ? 2 : 1);
      glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    }
    require(glGetError() == GL_NO_ERROR, "GPU drawing error");
    require(
        EGLExt.eglPresentationTimeANDROID(display, window, pts * 1000L)
            && eglSwapBuffers(display, window),
        "GPU submission failed");
  }

  public void close() {
    try {
      if (decoder != null) decoder.release();
    } catch (Exception ignored) {
    }
    extractor.release();
    if (output != null) output.release();
    if (image != null) image.release();
    if (display != EGL_NO_DISPLAY) {
      eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
      if (window != EGL_NO_SURFACE) eglDestroySurface(display, window);
      if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context);
      eglReleaseThread();
      eglTerminate(display);
    }
    if (input != null) input.release();
    if (pixels != null) pixels.recycle();
  }
}
