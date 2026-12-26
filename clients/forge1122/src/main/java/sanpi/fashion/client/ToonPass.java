package sanpi.fashion.client;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLContext;
import static org.lwjgl.opengl.GL20.*;

/** Optional local-space inverted hull plus view-space cel lighting. No world/lightmap state changes. */
final class ToonPass {
    static boolean enabled=true;
    static final int CLOTH=0, HAIR=1, SKIN=2, METAL=3;
    private int program,style,edge;
    private boolean failed;
    private static final String VERT=
        "#version 120\n"+
        "uniform float edge; varying vec3 normal; varying vec2 uv;\n"+
        "void main(){\n"+
        " vec4 p=gl_ModelViewMatrix*gl_Vertex;\n"+
        " normal=gl_NormalMatrix*gl_Normal;\n"+
        " uv=gl_MultiTexCoord0.xy;\n"+
        " if(edge>0.0){ vec3 n=normal*inversesqrt(max(dot(normal,normal),0.0000001));\n"+
        "   p.xyz+=vec3(n.xy,-1.35)*edge*length(gl_ModelViewMatrix[0].xyz); }\n"+
        " gl_Position=gl_ProjectionMatrix*p;\n"+
        "}\n";
    private static final String FRAG=
        "#version 120\n"+
        "uniform sampler2D atlas; uniform float edge; uniform int style;\n"+
        "varying vec3 normal; varying vec2 uv;\n"+
        "void main(){\n"+
        " vec4 tex=texture2D(atlas,uv); if(tex.a<0.01) discard;\n"+
        " if(edge>0.0){\n"+
        "   if(gl_FrontFacing) discard;\n"+
        "   vec3 ink=vec3(0.053,0.037,0.10)+tex.rgb*vec3(0.40,0.31,0.37);\n"+
        "   if(style==1)ink=vec3(0.27,0.05,0.12)+tex.rgb*vec3(0.34,0.28,0.34);\n"+
        "   if(style==2)ink=vec3(0.48,0.18,0.16)+tex.rgb*vec3(0.22,0.21,0.21);\n"+
        "   gl_FragColor=vec4(ink,tex.a); return; }\n"+
        " vec3 n=normal*inversesqrt(max(dot(normal,normal),0.0000001));\n"+
        " if(n.z<0.0) n=-n;\n"+
        " vec3 light=normalize(vec3(-0.48,0.64,0.60));\n"+
        " float k=dot(n,light); float band=1.0-smoothstep(0.04,0.17,k);\n"+
        " vec3 shade=vec3(0.79,0.79,0.90);\n"+
        " if(style==1)shade=vec3(0.91,0.73,0.82);\n"+
        " if(style==2){ shade=vec3(0.99,0.875,0.88); band=1.0-smoothstep(-0.21,0.16,k); }\n"+
        " float rim=1.0-smoothstep(0.04,0.36,n.z);\n"+
        " vec3 rgb=tex.rgb*mix(vec3(1.0),shade,band);\n"+
        " float sheen=(style==1 ? 0.102 : (style==2 ? 0.024 : 0.061));\n"+
        " rgb+=rim*sheen*vec3(1.0,0.86,0.90)*smoothstep(-0.36,0.44,k);\n"+
        " if(style==3)rgb+=0.19*smoothstep(0.90,0.96,dot(n,normalize(vec3(-0.31,0.47,1.0))));\n"+
        " gl_FragColor=vec4(rgb,tex.a);\n"+
        "}\n";

    boolean ready(){
        if(!enabled||failed||!GLContext.getCapabilities().OpenGL21||GL11.glGetInteger(GL_CURRENT_PROGRAM)!=0)return false;
        if(program==0)try{compile();}catch(RuntimeException ex){
            failed=true;
            dispose();
            FashionClient.LOG.warn("Toon shading disabled for this model",ex);
        }
        return program!=0;
    }
    private static int shader(int type,String src){
        int id=glCreateShader(type);
        if(id==0)throw new IllegalStateException("GL shader allocation failed");
        try{
            glShaderSource(id,src);
            glCompileShader(id);
            if(glGetShaderi(id,GL_COMPILE_STATUS)==0)throw new IllegalStateException(glGetShaderInfoLog(id,1000));
            return id;
        }catch(RuntimeException e){glDeleteShader(id);throw e;}
    }
    private void compile(){
        int vertex=0,fragment=0;
        try{
            vertex=shader(GL_VERTEX_SHADER,VERT);fragment=shader(GL_FRAGMENT_SHADER,FRAG);
            program=glCreateProgram();
            if(program==0)throw new IllegalStateException("GL program allocation failed");
            glAttachShader(program,vertex);glAttachShader(program,fragment);glLinkProgram(program);
            if(glGetProgrami(program,GL_LINK_STATUS)==0)throw new IllegalStateException(glGetProgramInfoLog(program,1000));
            style=glGetUniformLocation(program,"style");edge=glGetUniformLocation(program,"edge");
            glUseProgram(program);
            try{glUniform1i(glGetUniformLocation(program,"atlas"),0);}finally{glUseProgram(0);}
        }finally{
            if(vertex!=0)glDeleteShader(vertex);
            if(fragment!=0)glDeleteShader(fragment);
        }
    }
    void draw(BbMeshBuffer.Batch batch,int material,float outline){
        glUseProgram(program);
        try{
            glUniform1i(style,material);
            if(outline>0){
                glUniform1f(edge,outline);
                batch.draw();
            }
            glUniform1f(edge,0);
            batch.draw();
        }finally{glUseProgram(0);}
    }
    void dispose(){if(program!=0){glDeleteProgram(program);program=0;}}
}
