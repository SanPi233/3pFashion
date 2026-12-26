package sanpi.fashion.client;

import org.lwjgl.opengl.GL11;
import com.google.gson.JsonObject;
import sanpi.fashion.model.BbMesh;
import sanpi.fashion.model.SkinRig;
import org.lwjgl.util.vector.Matrix4f;
import org.lwjgl.util.vector.Vector4f;
import java.util.*;

/** Static meshes keep display lists. Animated weighted surfaces use a shared frame stream. */
final class BbMeshBuffer {
    final float[] origin,rotation;
    final List<Batch> batches=new ArrayList<>();

    final boolean weighted;
    final int material;
    final float outline;

    BbMeshBuffer(BbMesh mesh,List<BbRenderable.Texture> textures,boolean toon,JsonObject element,SkinRig.Skin skin){
        weighted=skin!=null;
        String type=element.has("toonMaterial")?element.get("toonMaterial").getAsString():"cloth";
        material="hair".equals(type)?ToonPass.HAIR:"skin".equals(type)?ToonPass.SKIN:
            "metal".equals(type)?ToonPass.METAL:ToonPass.CLOTH;
        float width=element.has("toonOutline")?element.get("toonOutline").getAsFloat():0;
        outline=Float.isFinite(width)?Math.min(.08F,Math.max(0,width)):0;
        origin=mesh.origin;
        rotation=mesh.rotation;
        for(Map.Entry<Integer,float[]> e:mesh.batches.entrySet()){
            Batch b=new Batch(textures.get(e.getKey()),e.getValue(),toon||weighted);
            if(weighted)b.stream=new SkinStream(skin,mesh.indices.get(e.getKey()),b);
            batches.add(b);
        }
    }

    void measure(Matrix4f transform,PreviewBounds bounds){
        Vector4f position=new Vector4f();
        for(Batch batch:batches){
            float[] v=batch.vertices;
            for(int i=0;i<v.length;i+=BbMesh.STRIDE){
                position.set(v[i],v[i+1],v[i+2],1);
                Matrix4f.transform(transform,position,position);
                bounds.add(-position.x/16,(24-position.y)/16,position.z/16);
            }
        }
    }

    void render(BbRenderable.TextureBinder binder,ToonPass pass,boolean deform){
        for(Batch batch:batches){
            binder.bind(batch.texture);
            batch.dynamic=deform;
            try{if(pass==null)batch.draw();else pass.draw(batch,material,outline);}
            finally{batch.dynamic=false;}
        }
    }

    void dispose(){
        for(Batch batch:batches)batch.release();
    }

    private static final class Position {
        final int x,y,z;
        Position(float[] v,int i){
            x=Float.floatToIntBits(v[i]+0f);y=Float.floatToIntBits(v[i+1]+0f);z=Float.floatToIntBits(v[i+2]+0f);
        }
        @Override public boolean equals(Object other){
            if(!(other instanceof Position))return false;
            Position p=(Position)other;
            return x==p.x&&y==p.y&&z==p.z;
        }
        @Override public int hashCode(){return (x*31+y)*31+z;}
    }

    // Weld only normal contributions, keeping independent UV coordinates across atlas seams.
    private static float[] smoothNormals(float[] v){
        Map<Position,float[]> sums=new HashMap<>();
        float[][] corners=new float[v.length/BbMesh.STRIDE][];
        for(int i=0;i<corners.length;i++){
            int j=i*BbMesh.STRIDE;
            Position key=new Position(v,j);
            corners[i]=sums.computeIfAbsent(key,k->new float[3]);
        }
        for(int i=0;i<corners.length;i+=3){
            int a=i*BbMesh.STRIDE,b=a+BbMesh.STRIDE,c=b+BbMesh.STRIDE;
            float x=v[b]-v[a],y=v[b+1]-v[a+1],z=v[b+2]-v[a+2];
            float u=v[c]-v[a],w=v[c+1]-v[a+1],t=v[c+2]-v[a+2];
            float nx=y*t-z*w,ny=z*u-x*t,nz=x*w-y*u;
            float len=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
            if(len<1e-12f)continue;
            for(int j=i;j<i+3;j++){
                // Weight by the corner angle so a quad's artificial diagonal leaves no crease.
                int o=j*BbMesh.STRIDE, left=(i+(j-i+1)%3)*BbMesh.STRIDE, right=(i+(j-i+2)%3)*BbMesh.STRIDE;
                double dot=0;
                for(int k=0;k<3;k++)dot+=(v[left+k]-v[o+k])*(v[right+k]-v[o+k]);
                float weight=(float)(Math.atan2(len,dot)/len);
                corners[j][0]+=nx*weight;corners[j][1]+=ny*weight;corners[j][2]+=nz*weight;
            }
        }
        float[] result=new float[corners.length*3];
        for(int i=0;i<corners.length;i++){
            float[] n=corners[i];
            float len=(float)Math.sqrt(n[0]*n[0]+n[1]*n[1]+n[2]*n[2]);
            if(len<1e-6f)result[i*3+2]=1;
            else for(int j=0;j<3;j++)result[i*3+j]=n[j]/len;
        }
        return result;
    }

    static final class Batch {
        final BbRenderable.Texture texture;
        final float[] vertices;
        int list;
        SkinStream stream;
        boolean dynamic;
        final float[] normals;
        Batch(BbRenderable.Texture texture,float[] vertices,boolean toon){
            this.texture=texture;
            this.vertices=vertices;
            normals=toon?smoothNormals(vertices):null;
        }
        void draw(){
            if(dynamic){stream.draw();return;}
            if(list==0){
                int id=GL11.glGenLists(1);
                if(id==0){emit();return;}
                try{
                    GL11.glNewList(id,GL11.GL_COMPILE);
                    try{emit();}finally{GL11.glEndList();}
                    list=id;
                }finally{
                    if(list==0)GL11.glDeleteLists(id,1);
                }
            }
            GL11.glCallList(list);
        }
        private void emit(){
            GL11.glBegin(GL11.GL_TRIANGLES);
            try{
                for(int i=0;i<vertices.length;i+=BbMesh.STRIDE){
                    if(normals!=null){
                        int n=i/BbMesh.STRIDE*3;
                        GL11.glNormal3f(normals[n],normals[n+1],normals[n+2]);
                    }
                    GL11.glTexCoord2f(vertices[i+3]/texture.width,vertices[i+4]/texture.height);
                    GL11.glVertex3f(vertices[i],vertices[i+1],vertices[i+2]);
                }
            }finally{GL11.glEnd();}
        }
        void release(){
            if(stream!=null)stream.release();
            if(list!=0){GL11.glDeleteLists(list,1);list=0;}
        }
    }
}
