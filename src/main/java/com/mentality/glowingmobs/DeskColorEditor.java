package com.mentality.glowingmobs;

import java.io.IOException;
import java.util.Locale;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** The shared color dialog for interface, targeting guides and invisible-entity highlighting. Draft only until Save. */
final class DeskColorEditor extends Screen {
    static final int[] QUICK={0xCAB6FF,0x68D8C1,0x48E5FF,0x80AAFF,0xFF92B6,0xFFD166,0xB7EE9C,0xFFFFFF};
    @FunctionalInterface interface Save {void set(int rgb) throws IOException;}
    private final Screen parent;
    private final Save save;
    private final ColorPickerModel model=new ColorPickerModel();
    private TextFieldWidget hex;
    private DeskControl commit;
    private int x,y,w,h,top,svw,svh,hue,drag;
    private boolean syncing,valid=true;
    private String draft;
    private Text error;
    DeskColorEditor(Screen parent,Text title,int rgb,Save save){
        super(title);this.parent=parent;this.save=save;model.reset(rgb);draft=hex(rgb);
    }
    private static String hex(int rgb){return String.format(Locale.ROOT,"#%06X",rgb);}
    private static Text t(String k){return Text.translatable("mentalitygm.ui."+k);}
    @Override public boolean shouldPause(){return false;}
    @Override public void close(){if(client!=null)client.setScreen(parent);}
    private DeskControl button(int xx,int yy,int ww,int hh,Text label,Runnable action){
        return addDrawableChild(new DeskControl(textRenderer,xx,yy,ww,hh,label,action));
    }
    @Override protected void init(){
        w=Math.min(310,width-16);h=Math.min(244,height-12);x=(width-w)/2;y=(height-h)/2;
        top=y+32;svw=w-43;hue=x+w-25;svh=h-113;drag=0;
        int presetsY=top+svh+7,slot=(w-20)/QUICK.length;
        for(int i=0;i<QUICK.length;i++){
            int value=QUICK[i];DeskControl b=button(x+10+slot*i,presetsY,slot-2,15,Text.literal(hex(value)),()->{model.setRgb(value);sync();});
            b.style(DeskControl.Style.COLOR).tint(value);b.setTooltip(Tooltip.of(Text.literal(hex(value))));
        }
        int fy=presetsY+21;
        hex=addDrawableChild(new TextFieldWidget(textRenderer,x+33,fy,w-44,16,t("hexinput")));
        hex.setMaxLength(7);hex.setText(draft);hex.setChangedListener(value->{
            if(syncing)return;draft=value;error=null;
            try{model.setRgb(Settings.parseInputColor(value));valid=true;}catch(IllegalArgumentException ex){valid=false;}
            commit.active=valid;
        });
        int half=(w-22)/2;
        button(x+10,y+h-25,half-1,18,t("cancel"),this::close);
        commit=button(x+12+half,y+h-25,w-half-22,18,t("savecolor"),this::apply).style(DeskControl.Style.PRIMARY);
        commit.active=valid;
    }
    private void apply(){
        if(!valid)return;
        try{save.set(model.rgb());close();}
        catch(IllegalArgumentException ex){error=t("error.color");}
        catch(IOException ex){error=t(Settings.readOnly()?"error.readonly":"error.write");}
    }
    private void sync(){error=null;valid=true;commit.active=true;syncing=true;
        try{draft=hex(model.rgb());hex.setText(draft);}finally{syncing=false;}
    }
    private void move(double mx,double my){
        if(drag==1)model.selectSV(mx-x-10,my-top,svw,svh);else model.selectHue(my-top,svh);
        sync();
    }
    @Override public boolean mouseClicked(double mx,double my,int b){
        if(b==0&&my>=top&&my<top+svh){
            if(mx>=x+10&&mx<x+10+svw)drag=1;
            else if(mx>=hue&&mx<hue+15)drag=2;
            if(drag!=0){setFocused(null);move(mx,my);return true;}
        }
        return super.mouseClicked(mx,my,b);
    }
    @Override public boolean mouseDragged(double mx,double my,int b,double dx,double dy){
        if(b==0&&drag!=0){move(mx,my);return true;}return super.mouseDragged(mx,my,b,dx,dy);
    }
    @Override public boolean mouseReleased(double mx,double my,int b){
        if(b==0&&drag!=0){move(mx,my);drag=0;return true;}return super.mouseReleased(mx,my,b);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if((key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER)&&getFocused()==hex){apply();return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override public void tick(){hex.tick();}
    @Override public void render(DrawContext c,int mx,int my,float delta){
        renderBackground(c);c.fill(x,y,x+w,y+h,DeskControl.PAPER);c.drawBorder(x,y,w,h,DeskControl.EDGE);
        c.drawText(textRenderer,getTitle(),x+10,y+9,DeskControl.INK,false);
        c.drawText(textRenderer,t("picker.help"),x+10,y+21,DeskControl.SOFT,false);
        c.draw(()->{
            for(int i=0;i<48;i++){
                int tint=ColorPickerModel.rgb(model.hue(),i/47f,1);
                c.fillGradient(x+10+i*svw/48,top,x+10+(i+1)*svw/48,top+svh,0xFF000000|tint,0xFF000000);
                c.fill(hue,top+i*svh/48,hue+15,top+(i+1)*svh/48,0xFF000000|ColorPickerModel.rgb(i/48f,1,1));
            }
            int sx=x+10+Math.round(model.saturation()*(svw-1)),sy=top+Math.round((1-model.value())*(svh-1));
            c.drawBorder(sx-3,sy-3,7,7,0xFF161616);c.drawBorder(sx-2,sy-2,5,5,0xFFFFFFFF);
            c.drawBorder(hue-1,top+Math.round(model.hue()*(svh-1))-1,17,3,0xFFFFFFFF);
            c.fill(x+10,hex.getY(),x+27,hex.getY()+16,0xFF000000|model.rgb());
        });
        if(!valid||error!=null)c.drawText(textRenderer,error==null?t("error.color"):error,x+10,y+h-36,0xFFFF9C9C,false);
        super.render(c,mx,my,delta);
    }
}
