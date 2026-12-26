package sanpi.fashion.client;

final class PreviewBounds {
    float minX=Float.POSITIVE_INFINITY,minY=Float.POSITIVE_INFINITY,minZ=Float.POSITIVE_INFINITY;
    float maxX=Float.NEGATIVE_INFINITY,maxY=Float.NEGATIVE_INFINITY,maxZ=Float.NEGATIVE_INFINITY;
    void add(float x,float y,float z){minX=Math.min(minX,x);minY=Math.min(minY,y);minZ=Math.min(minZ,z);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);maxZ=Math.max(maxZ,z);}
    void finish(){if(!Float.isFinite(minX)){add(-.5F,0,-.5F);add(.5F,1.8F,.5F);}}
    float x(){return(minX+maxX)/2;}float y(){return(minY+maxY)/2;}float z(){return(minZ+maxZ)/2;}
    float frontSpan(){return Math.max(.1F,Math.max(maxX-minX,maxY-minY))*1.12F;}
    float rotationSpan(){float x=maxX-minX,y=maxY-minY,z=maxZ-minZ;return Math.max(.1F,(float)Math.sqrt(x*x+y*y+z*z))*1.06F;}
    float rotatingWidth(float aspect,float elevation){float x=maxX-minX,y=maxY-minY,z=maxZ-minZ;float radius=(float)Math.sqrt(x*x+z*z),rad=elevation*(float)Math.PI/180;
        float projectedHeight=y*(float)Math.cos(rad)+radius*(float)Math.sin(rad);return Math.max(.1F,Math.max(radius,projectedHeight/aspect))*1.12F;}
}
