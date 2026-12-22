package com.mentality.glowingmobs;

import java.nio.*;
import java.util.Map;
import java.util.logging.Logger;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL13.*;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;
import org.lwjgl.system.MemoryStack;

/** Private, depth-tested model surface. It never writes to the world's depth buffer or alters the shared glow pass. */
final class ShaderSurface {
    private static final String VERT="""
        #version 150
        in vec3 position; in vec2 uv; in vec3 tint;
        uniform mat4 projection; uniform int screen;
        out vec2 tex; out vec3 hue;
        void main(){
            if(screen==1){
                vec2 p=vec2((gl_VertexID==1)?2.0:0.0,(gl_VertexID==2)?2.0:0.0);
                gl_Position=vec4(p*2.0-1.0,0.0,1.0);tex=p;hue=vec3(1);
            }else{gl_Position=projection*vec4(position,1.0);tex=uv;hue=tint;}
        }
        """;
    private static final String FRAG="""
        #version 150
        uniform sampler2D image; uniform int screen;
        in vec2 tex; in vec3 hue; out vec4 fragColor;
        void main(){
            vec4 source=texture(image,tex);
            if(source.a<0.1)discard;
            if(screen==1){fragColor=vec4(source.rgb,0.86*source.a);return;}
            float luminance=dot(source.rgb,vec3(0.2126,0.7152,0.0722));
            fragColor=vec4(hue*(0.30+0.70*luminance),source.a);
        }
        """;
    private static int program,vao,vbo,ebo,fbo,texture,depth,w,h,mode,projection;
    private static FloatBuffer upload;
    private static boolean failed;
    private static int shader(int type,String source) {
        int shader=glCreateShader(type);
        glShaderSource(shader,source);glCompileShader(shader);
        if(glGetShaderi(shader,GL_COMPILE_STATUS)==GL_FALSE){
            String msg=glGetShaderInfoLog(shader);glDeleteShader(shader);throw new IllegalStateException(msg);
        }
        return shader;
    }
    private static void init() {
        if(program!=0)return;
        int vertex=shader(GL_VERTEX_SHADER,VERT),fragment=0;
        try{
            fragment=shader(GL_FRAGMENT_SHADER,FRAG);
            program=glCreateProgram();glAttachShader(program,vertex);glAttachShader(program,fragment);
            glBindAttribLocation(program,0,"position");glBindAttribLocation(program,1,"uv");glBindAttribLocation(program,2,"tint");
            glLinkProgram(program);
            if(glGetProgrami(program,GL_LINK_STATUS)==GL_FALSE)throw new IllegalStateException(glGetProgramInfoLog(program));
        } finally {glDeleteShader(vertex);if(fragment!=0)glDeleteShader(fragment);}
        mode=glGetUniformLocation(program,"screen");projection=glGetUniformLocation(program,"projection");
        vao=glGenVertexArrays();vbo=glGenBuffers();ebo=glGenBuffers();
        glBindVertexArray(vao);glBindBuffer(GL_ARRAY_BUFFER,vbo);glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ebo);
        for(int i=0;i<3;i++)glEnableVertexAttribArray(i);
        glVertexAttribPointer(0,3,GL_FLOAT,false,32,0);glVertexAttribPointer(1,2,GL_FLOAT,false,32,12);
        glVertexAttribPointer(2,3,GL_FLOAT,false,32,20);
        int[] indices=new int[ShaderFill.MAX_QUADS*6];
        for(int i=0;i<indices.length/6;i++){int j=i*6,k=i*4;
            indices[j]=k;indices[j+1]=k+1;indices[j+2]=k+2;indices[j+3]=k+2;indices[j+4]=k+3;indices[j+5]=k;}
        glBufferData(GL_ELEMENT_ARRAY_BUFFER,indices,GL_STATIC_DRAW);
        fbo=glGenFramebuffers();texture=glGenTextures();depth=glGenRenderbuffers();
    }
    private static void size(int width,int height) {
        // Bound transient render storage on large/HiDPI displays (~32 MiB at 4MP).
        double scale=Math.min(1, Math.sqrt(4_194_304.0/((double)width*height)));
        int nw=Math.max(1,(int)Math.floor(width*scale)),nh=Math.max(1,(int)Math.floor(height*scale));
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER,fbo);
        if(nw==w&&nh==h)return;
        glBindTexture(GL_TEXTURE_2D,texture);
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,nw,nh,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,texture,0);
        glBindRenderbuffer(GL_RENDERBUFFER,depth);glRenderbufferStorage(GL_RENDERBUFFER,GL_DEPTH_COMPONENT24,nw,nh);
        glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_RENDERBUFFER,depth);
        if(glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Model surface is unavailable");
        w=nw;h=nh;
    }
    private static void toggle(int cap,boolean on){if(on)glEnable(cap);else glDisable(cap);}
    static void release(){
        if(program!=0)glDeleteProgram(program);
        if(vao!=0)glDeleteVertexArrays(vao);
        if(vbo!=0)glDeleteBuffers(vbo);
        if(ebo!=0)glDeleteBuffers(ebo);
        if(fbo!=0)glDeleteFramebuffers(fbo);
        if(texture!=0)glDeleteTextures(texture);
        if(depth!=0)glDeleteRenderbuffers(depth);
        program=vao=vbo=ebo=fbo=texture=depth=w=h=0;upload=null;
    }
    static boolean draw(Matrix4f proj,Map<Identifier,ShaderFill.Batch> batches) {
        if(failed)return false;
        try(MemoryStack s=MemoryStack.stackPush()) {
            IntBuffer vp=s.mallocInt(4);glGetIntegerv(GL_VIEWPORT,vp);
            if(vp.get(2)<=0||vp.get(3)<=0)return false;
            int dest=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING),oldProgram=glGetInteger(GL_CURRENT_PROGRAM),
                oldVao=glGetInteger(GL_VERTEX_ARRAY_BINDING),oldBuffer=glGetInteger(GL_ARRAY_BUFFER_BINDING),
                oldRb=glGetInteger(GL_RENDERBUFFER_BINDING),unit=glGetInteger(GL_ACTIVE_TEXTURE),
                oldUnpack=glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING),depthFunc=glGetInteger(GL_DEPTH_FUNC);
            glActiveTexture(GL_TEXTURE0);int oldTex=glGetInteger(GL_TEXTURE_BINDING_2D);
            boolean blend=glIsEnabled(GL_BLEND),dep=glIsEnabled(GL_DEPTH_TEST),cull=glIsEnabled(GL_CULL_FACE),
                scissor=glIsEnabled(GL_SCISSOR_TEST),stencil=glIsEnabled(GL_STENCIL_TEST),depthWrite=glGetBoolean(GL_DEPTH_WRITEMASK);
            ByteBuffer mask=s.malloc(4);glGetBooleanv(GL_COLOR_WRITEMASK,mask);
            int sr=glGetInteger(GL_BLEND_SRC_RGB),dr=glGetInteger(GL_BLEND_DST_RGB),
                sa=glGetInteger(GL_BLEND_SRC_ALPHA),da=glGetInteger(GL_BLEND_DST_ALPHA),
                eqR=glGetInteger(GL_BLEND_EQUATION_RGB),eqA=glGetInteger(GL_BLEND_EQUATION_ALPHA);
            try{
                init();glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);size(vp.get(2),vp.get(3));glViewport(0,0,w,h);
                glDisable(GL_SCISSOR_TEST);glDisable(GL_STENCIL_TEST);glDisable(GL_CULL_FACE);glDisable(GL_BLEND);glEnable(GL_DEPTH_TEST);
                glDepthFunc(GL_LEQUAL);glDepthMask(true);glColorMask(true,true,true,true);
                glClearBufferfv(GL_COLOR,0,s.floats(0f,0f,0f,0f));glClearBufferfv(GL_DEPTH,0,s.floats(1f));
                glUseProgram(program);glUniform1i(mode,0);glUniformMatrix4fv(projection,false,proj.get(s.mallocFloat(16)));
                glBindVertexArray(vao);glBindBuffer(GL_ARRAY_BUFFER,vbo);
                boolean drew=false;
                for(var entry:batches.entrySet()){
                    var b=entry.getValue();if(b.size==0)continue;
                    if(upload==null || upload.capacity()<b.size)upload=BufferUtils.createFloatBuffer(b.data.length);
                    upload.clear();upload.put(b.data,0,b.size).flip();
                    glBindTexture(GL_TEXTURE_2D,MinecraftClient.getInstance().getTextureManager().getTexture(entry.getKey()).getGlId());
                    glBufferData(GL_ARRAY_BUFFER,upload,GL_STREAM_DRAW);glDrawElements(GL_TRIANGLES,b.size/32*6,GL_UNSIGNED_INT,0L);drew=true;
                }
                if(drew){
                    glBindFramebuffer(GL_DRAW_FRAMEBUFFER,dest);glViewport(vp.get(0),vp.get(1),vp.get(2),vp.get(3));
                    glDisable(GL_DEPTH_TEST);glDepthMask(false);glEnable(GL_BLEND);
                    glBlendEquationSeparate(GL_FUNC_ADD,GL_FUNC_ADD);glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ZERO,GL_ONE);
                    glUniform1i(mode,1);glBindTexture(GL_TEXTURE_2D,texture);glDrawArrays(GL_TRIANGLES,0,3);
                }
                return drew;
            } catch(RuntimeException e){
                failed=true;Logger.getLogger("MentalityGM").warning("Model shader unavailable: "+e.getMessage());release();return false;
            } finally{
                glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,oldTex);glActiveTexture(unit);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER,dest);glBindRenderbuffer(GL_RENDERBUFFER,oldRb);
                glBindVertexArray(oldVao);glBindBuffer(GL_ARRAY_BUFFER,oldBuffer);glBindBuffer(GL_PIXEL_UNPACK_BUFFER,oldUnpack);glUseProgram(oldProgram);
                glViewport(vp.get(0),vp.get(1),vp.get(2),vp.get(3));glDepthFunc(depthFunc);glDepthMask(depthWrite);
                glColorMask(mask.get(0)!=0,mask.get(1)!=0,mask.get(2)!=0,mask.get(3)!=0);
                glBlendFuncSeparate(sr,dr,sa,da);glBlendEquationSeparate(eqR,eqA);
                toggle(GL_BLEND,blend);toggle(GL_DEPTH_TEST,dep);toggle(GL_CULL_FACE,cull);toggle(GL_SCISSOR_TEST,scissor);toggle(GL_STENCIL_TEST,stencil);
            }
        }
    }
}
