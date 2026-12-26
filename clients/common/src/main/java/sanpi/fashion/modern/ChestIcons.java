package sanpi.fashion.modern;

/** Vanilla chest coordinates, in scaled GUI pixels. Tooltip stays under vanilla control. */
final class ChestIcons {
    interface View {
        void fill(int x1,int y1,int x2,int y2,int color);
        void draw(FashionSession.Skin skin, Outfit model,int x,int y,int size);
    }
    private final View view;
    private final FashionSession session;
    private final int mouseX,mouseY,margin,height;
    private FashionSession.Skin hover;

    ChestIcons(View view, FashionSession session,int mouseX,int mouseY,int margin,int height) {
        this.view=view;this.session=session;this.mouseX=mouseX;this.mouseY=mouseY;
        this.margin=margin;this.height=height;
    }
    void slot(int x,int y,String name,int count) {
        if (name==null || name.isEmpty()) return;
        var skin=session.find(name);
        if (skin==null) return;
        Outfit model=session.get(skin);
        if (model==null) {
            session.request(skin);
            return;
        }
        if (model.icon==null) return;
        boolean selected=mouseX>=x-1 && mouseX<x+17 && mouseY>=y-1 && mouseY<y+17;
        if (selected) hover=skin;
        if (count!=1) return;
        view.fill(x,y,x+16,y+16,selected?0xffc6c6c6:0xff8b8b8b);
        view.draw(skin,model,x,y,16);
    }
    void tooltip() {
        if (hover==null) return;
        int size=Math.min(96,margin-18);
        if (size<40) return;
        // Opposite the vanilla text tooltip, never on top of price or controls.
        int x=mouseX<88 ? -size-10 : 186;
        int y=Math.min(Math.max(8,mouseY-size/2),height-size-8);
        view.fill(x-3,y-3,x+size+3,y+size+3,0xf0190d25);
        view.fill(x-2,y-2,x+size+2,y+size+2,0xf00e0818);
        view.draw(hover,session.get(hover),x,y,size);
    }
}
