package sanpi.fashion.client;

import java.nio.FloatBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;
import org.lwjgl.util.vector.Matrix4f;
import sanpi.fashion.model.BbMesh;
import sanpi.fashion.model.SkinRig;

/** A weighted mesh uses a reusable CPU stream for both the color and outline passes.
 * This works with the 1.12 compatibility profile even when another shader owns the program.
 */
final class SkinStream {
    final SkinRig.Skin skin;
    final int[] ids;
    final float[] vertices,normals;
    final float[] interleaved;
    private final Matrix4f[] normalMatrices;
    private FloatBuffer data;
    SkinStream(SkinRig.Skin skin,int[] ids,BbMeshBuffer.Batch batch){
        this.skin=skin;this.ids=ids;
        vertices=batch.vertices;normals=batch.normals;
        interleaved=new float[ids.length*8];
        normalMatrices=new Matrix4f[skin.bones.length];
        for(int i=0;i<normalMatrices.length;i++)normalMatrices[i]=new Matrix4f();
        for(int i=0;i<ids.length;i++){
            interleaved[i*8]=vertices[i*BbMesh.STRIDE+3]/batch.texture.width;
            interleaved[i*8+1]=vertices[i*BbMesh.STRIDE+4]/batch.texture.height;
        }
    }
    void update(Matrix4f[] matrices){
        int count=matrices.length;
        for(int i=0;i<count;i++){
            Matrix4f normal=normalMatrices[i];
            if(Matrix4f.invert(matrices[i],normal)==null)normal.setIdentity();
            else Matrix4f.transpose(normal,normal);
        }
        for(int i=0;i<ids.length;i++){
            int src=i*BbMesh.STRIDE,offset=ids[i]*count;
            float x=vertices[src],y=vertices[src+1],z=vertices[src+2];
            float nx=normals[i*3],ny=normals[i*3+1],nz=normals[i*3+2];
            float X=0,Y=0,Z=0,U=0,V=0,W=0;
            for(int j=0;j<count;j++){
                float w=skin.weights[offset+j];
                if(w==0)continue;
                Matrix4f a=matrices[j],n=normalMatrices[j];
                X+=w*(a.m00*x+a.m10*y+a.m20*z+a.m30);
                Y+=w*(a.m01*x+a.m11*y+a.m21*z+a.m31);
                Z+=w*(a.m02*x+a.m12*y+a.m22*z+a.m32);
                U+=w*(n.m00*nx+n.m10*ny+n.m20*nz);
                V+=w*(n.m01*nx+n.m11*ny+n.m21*nz);
                W+=w*(n.m02*nx+n.m12*ny+n.m22*nz);
            }
            float len=(float)Math.sqrt(U*U+V*V+W*W);
            if(len<1e-8f){U=nx;V=ny;W=nz;len=1;}
            int k=i*8;
            interleaved[k+2]=U/len;interleaved[k+3]=V/len;interleaved[k+4]=W/len;
            interleaved[k+5]=X;interleaved[k+6]=Y;interleaved[k+7]=Z;
        }
        if(data==null)data=BufferUtils.createFloatBuffer(interleaved.length);
        data.clear();data.put(interleaved);data.flip();
    }
    void draw(){
        GL11.glInterleavedArrays(GL11.GL_T2F_N3F_V3F,0,data);
        GL11.glDrawArrays(GL11.GL_TRIANGLES,0,ids.length);
    }
    void release(){data=null;}
    static void render(SkinPose pose,BbRenderable.TextureBinder binder,ToonPass pass){
        // Restore array pointers, active client texture unit and VBO even on a failed draw.
        boolean vbo=GLContext.getCapabilities().OpenGL15;
        int binding=vbo?GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING):0;
        GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        GL11.glPushMatrix();
        try{
            if(binding!=0)GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,0);
            if(GLContext.getCapabilities().OpenGL13){
                GL13.glClientActiveTexture(GL13.GL_TEXTURE1);
                GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
                GL13.glClientActiveTexture(GL13.GL_TEXTURE0);
            }
            GL11.glScalef(-1F/16F,-1F/16F,1F/16F);GL11.glTranslatef(0,-24,0);
            pose.render(binder,pass);
        }finally{
            GL11.glPopMatrix();
            GL11.glPopClientAttrib();
            if(binding!=0)GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,binding);
        }
    }
}
