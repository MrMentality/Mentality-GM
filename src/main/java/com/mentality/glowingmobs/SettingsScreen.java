package com.mentality.glowingmobs;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.text.OrderedText;
import static com.mentality.glowingmobs.DeskControl.Style.*;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.util.*;

import static com.mentality.glowingmobs.Settings.Kind.*;

/** A pure client screen: all changes are to MentalityGM's local preferences. */
public final class SettingsScreen extends Screen {
    private enum Tab { MOBS, PLAYERS, PRESETS, OPTIONS }
    private enum OptionPage { DISPLAY, VISIBILITY, RANGE, GUIDES, APPEARANCE }
    private OptionPage section=OptionPage.DISPLAY;
    private boolean projectilePage;
    private int projectilePageIndex,projectilePageSize,projectileRowsEnd;
    private static final List<Settings.Projectile> PROJECTILES=List.of(Settings.Projectile.values());
    private long changedAt=System.nanoTime();
    private Tab priorTab;
    private enum RangeTarget {
        HIGHLIGHT, LABELS, HEARTS;
        Settings.DistanceMode mode(){return switch(this){
            case HIGHLIGHT->Settings.distanceMode(); case LABELS->Settings.labelDistanceMode(); case HEARTS->Settings.healthDistanceMode();};}
        boolean chunks(){return mode()==Settings.DistanceMode.CHUNKS;}
        int minimum(){return chunks()?0:this==HIGHLIGHT?Settings.MIN_BLOCK_RADIUS:Settings.MIN_LABEL_BLOCK_RADIUS;}
        int maximum(){return chunks()?Settings.MAX_CHUNK_RADIUS:Settings.MAX_BLOCK_RADIUS;}
        int radius(){return switch(this){
            case HIGHLIGHT->chunks()?Settings.chunkRadius():Settings.distance();
            case LABELS->chunks()?Settings.labelChunkRadius():Settings.labelDistance();
            case HEARTS->chunks()?Settings.healthChunkRadius():Settings.healthDistance();};}
        void setMode(Settings.DistanceMode mode) throws IOException {
            switch(this){case HIGHLIGHT->Settings.distanceMode(mode);case LABELS->Settings.labelDistanceMode(mode);case HEARTS->Settings.healthDistanceMode(mode);}
        }
        void setRadius(int value) throws IOException {
            switch(this){
                case HIGHLIGHT->{if(chunks())Settings.chunkRadius(value);else Settings.distance(value);}
                case LABELS->{if(chunks())Settings.labelChunkRadius(value);else Settings.labelDistance(value);}
                case HEARTS->{if(chunks())Settings.healthChunkRadius(value);else Settings.healthDistance(value);}
            }
        }
        String blockTip(){return switch(this){
            case HIGHLIGHT->"distance.blockstip";case LABELS->"range.labels.blockstip";case HEARTS->"range.hearts.blockstip";};}
        String invalid(){return chunks()?"error.chunkRadius":switch(this){
            case HIGHLIGHT->"error.distance";case LABELS->"error.labeldistance";case HEARTS->"error.healthdistance";};}
    }
    private RangeTarget detailRange=RangeTarget.LABELS;
    private final EnumMap<RangeTarget,TextFieldWidget> rangeFields=new EnumMap<>(RangeTarget.class);
    private enum CatalogFilter { ALL, VANILLA, MODDED, CONFIGURED;
        CatalogFilter next() { return values()[(ordinal()+1)%values().length]; }
    }
    private enum DragTarget { NONE, HUE, SV }
    private record Row(String id,String label) {
        String namespace() { int index=id.indexOf(':'); return index<0?"":id.substring(0,index); }
    }
    @FunctionalInterface private interface Change { void run() throws IOException; }
    private final Screen parent;
    private Tab tab = Tab.MOBS;
    private int frameX,frameW;
    private boolean rail;
    private final Map<String,DeskControl> groupControls=new HashMap<>();
    private int x,y,w,h,body,bottom,left,right,rw,page,rowCount;
    private String selected="passive",query="",draft="";
    private Settings.Kind kind=GROUP;
    private Text status;
    private boolean error,confirmDelete;
    private TextFieldWidget queryBox,colorBox,nameBox;
    private final List<ButtonWidget> rowButtons=new ArrayList<>();
    private final List<Row> all=new ArrayList<>(),filtered=new ArrayList<>();
    private ButtonWidget prev,next,setColor,inherit,hide,catalogFilterButton;
    private CatalogFilter catalogFilter=CatalogFilter.ALL;
    private DragTarget drag=DragTarget.NONE;
    private final ColorPickerModel picker=new ColorPickerModel();
    private int pickerTop,pickerHeight,svWidth,hueX;
    private boolean writingHex,validHex=true,autoSaved,autoDraft;
    private final List<ButtonWidget> swatches=new ArrayList<>();
    private static final int PANEL=DeskControl.PAPER, SURFACE=DeskControl.PANEL, LINE=DeskControl.EDGE, TEXT=DeskControl.INK, MUTED=DeskControl.SOFT;
    private static final int[] PALETTE={0x59E391,0xFF606B,0xFFFFFF,0x56B9FF,0xFFBE60,0xAE88FE};
    public SettingsScreen(Screen parent) { super(t("title")); this.parent=parent; }
    private static Text t(String key,Object... values) {return Text.translatable("mentalitygl.ui."+key,values);}
    private String profileLabel(String name){
        if(!Settings.hasLocalizedTextureTitle(name))return name;
        String local=t("texture.name").getString()+name.substring(Settings.TEXTURE_TEMPLATE.length());
        // User-defined names, including a literal translation, remain recognizable and selectable.
        return !name.equalsIgnoreCase(local)&&Settings.names().stream().anyMatch(n->n.equalsIgnoreCase(local))?local+" · GM":local;
    }
    private static String hex(int color) {return String.format(Locale.ROOT,"#%06X",color);}
    @Override public boolean shouldPause() {return false;}
    @Override public void close() {if(client!=null) client.setScreen(parent);}
    @Override protected void init() {rebuild();}
    private DeskControl button(int xx,int yy,int ww,int hh,Text label,Runnable action) {
        return addDrawableChild(new DeskControl(textRenderer,xx,yy,Math.max(1,ww),hh,label,action));
    }
    private TextFieldWidget field(int xx,int yy,int ww,int hh,int max,Text name,String value) {
        TextFieldWidget f=new TextFieldWidget(textRenderer,xx,yy,Math.max(1,ww),hh,name) {
            @Override public int getInnerWidth(){return Math.max(1,super.getInnerWidth()-8);}
            @Override public void onClick(double mx,double my){super.onClick(mx-4,my);}
            @Override public void renderButton(DrawContext c,int mx,int my,float delta){
                int bx=getX(),by=getY();
                c.fill(bx,by,bx+getWidth(),by+getHeight(),0xFF171922);
                c.drawBorder(bx,by,getWidth(),getHeight(),isFocused()?DeskControl.accent():LINE);
                c.getMatrices().push();
                try{c.getMatrices().translate(4,(getHeight()-8)/2,0);super.renderButton(c,mx,my,delta);}
                finally{c.getMatrices().pop();}
            }
        };
        f.setDrawsBackground(false);
        f.setEditableColor(TEXT); f.setMaxLength(max); f.setText(value); f.setPlaceholder(name); return addDrawableChild(f);
    }
    private void rebuild() {
        clearChildren(); rowButtons.clear(); swatches.clear(); queryBox=null;colorBox=null;nameBox=null;rangeFields.clear();prev=null;next=null;setColor=null;inherit=null;hide=null;catalogFilterButton=null;drag=DragTarget.NONE;
        groupControls.clear();
        frameW=Math.min(716,width-8); h=Math.min(368,height-8);
        frameX=(width-frameW)/2;y=(height-h)/2;rail=switch(Settings.menuLayout()){
            case AUTO -> frameW>=454;
            case TABS -> false;
            case SIDEBAR -> frameW>=418;
        };
        int railWidth=rail?Math.min(116,frameW/5):0;
        x=frameX+railWidth;w=frameW-railWidth;
        body=y+(rail?45:54);bottom=y+h-29;
        left=(w-25)*48/100;right=x+left+16;rw=x+w-8-right;
        int available=w-16;
        for(Tab target:Tab.values()) {int i=target.ordinal();
            int xx=rail?frameX+6:x+8+available*i/4, yy=rail?y+55+i*26:y+29;
            int ww=rail?railWidth-12:x+8+available*(i+1)/4-xx-2;
            button(xx,yy,ww,rail?23:18,t("tab."+target.name().toLowerCase(Locale.ROOT)),()->changeTab(target))
                    .nav(i,rail).selected(tab==target);
        }
        if(tab==Tab.OPTIONS) createOptions();
        else if(tab==Tab.PRESETS) createPresets();
        else createRules();
        button(x+w-65,y+h-23,57,18,t("done"),this::close).style(PRIMARY);
    }
    private void changeTab(Tab nextTab) {
        if(tab==nextTab) return; projectilePage=false; priorTab=tab;changedAt=System.nanoTime();tab=nextTab; page=0;query="";draft="";status=null;confirmDelete=false;
        selected=tab==Tab.PLAYERS?"players":"passive";kind=GROUP;catalogFilter=CatalogFilter.ALL; rebuild();
    }
    private void change(Change action, boolean resetList) {
        try {
            action.run(); status=t("saved");error=false;confirmDelete=false;
            if(resetList) rebuild(); else {refreshList(); refreshDetail();}
        } catch(IllegalArgumentException ex) {error=true;status=t("error."+switch(String.valueOf(ex.getMessage())) {
            case "duplicate", "limit", "last", "name", "color", "key", "distance", "chunkRadius" -> ex.getMessage(); default -> "input";});
        } catch(IOException ex) {error=true;status=t(Settings.readOnly()?"error.readonly":"error.write");}
    }
    private void createRules() {
        if(tab==Tab.MOBS) {
            String[] ids={"passive","hostile","neutral"};
            int space=w-16;
            for(int i=0;i<ids.length;i++) {String id=ids[i]; int xx=x+8+i*space/3;
                groupControls.put(id,button(xx,body,space*(i+1)/3-i*space/3-2,18,t("group."+id),()->pick(GROUP,id)).style(CHIP));}
        } else {
            DeskControl b=button(x+8,body,w-16,18,t("allplayers"),()->pick(GROUP,"players")).style(CHIP); groupControls.put("players",b); b.setTooltip(Tooltip.of(t("allplayers.tip")));
        }
        queryBox=field(x+8,body+25,left-1,18,256,t(tab==Tab.MOBS?"findmob":"findplayer"),query);
        queryBox.setTooltip(Tooltip.of(t("enterhint")));
        queryBox.setChangedListener(value->{query=value;page=0;refreshList();});
        if(tab==Tab.MOBS) {
            catalogFilterButton=button(x+8,body+47,left-1,16,filterLabel(),()->{
                catalogFilter=catalogFilter.next();catalogFilterButton.setMessage(filterLabel());page=0;refreshList();
            });
            catalogFilterButton.setTooltip(Tooltip.of(t("catalog.tip")));
        }
        int rowY=body+(tab==Tab.MOBS?66:48);
        rowCount=Math.max(1,(bottom-26-rowY)/19);
        for(int i=0;i<rowCount;i++) {final int n=i;
            rowButtons.add(button(x+8,rowY+i*19,left-1,18,Text.empty(),()->{int at=page*rowCount+n; if(at<filtered.size()) {
                Row r=filtered.get(at);pick(tab==Tab.MOBS?MOB:PLAYER,r.id);}}));}
        int yy=bottom-20;
        prev=button(x+8,yy,22,18,Text.literal("<"),()->movePage(-1));prev.setTooltip(Tooltip.of(t("previous")));
        next=button(x+left-15,yy,22,18,Text.literal(">"),()->movePage(1));next.setTooltip(Tooltip.of(t("next")));

        pickerTop=body+50; pickerHeight=Math.min(116,Math.max(28,bottom-pickerTop-63));
        svWidth=rw-16;hueX=right+rw-12;
        int colorY=pickerTop+pickerHeight+4;
        colorBox=field(right+18,colorY,rw-59,18,7,t("hexinput"),"");
        colorBox.setChangedListener(this::hexEdited);
        setColor=button(right+rw-39,colorY,39,18,t("apply"),this::applyDraft).style(PRIMARY);
        for(int i=0;i<PALETTE.length;i++) {
            int value=PALETTE[i], xx=right+rw*i/PALETTE.length;
            ButtonWidget sw=button(xx,colorY+21,right+rw*(i+1)/PALETTE.length-xx-1,16,Text.literal(hex(value)),()->{picker.setRgb(value);startDraft();}).style(COLOR).tint(value);
            sw.setTooltip(Tooltip.of(Text.literal(hex(value))));swatches.add(sw);
        }
        int half=rw/2;
        hide=button(right,colorY+40,half-1,17,t("hide"),()->{picker.hide();startDraft();});
        inherit=button(right+half,colorY+40,rw-half,17,t("inherit"),()->{
            if(textureGroupEditor()){
                picker.setRgb(Settings.defaultGroupRgb(selected));autoDraft=true;status=null;error=false;syncHex();
            }else{picker.inherit();startDraft();}
        });
        hide.setTooltip(Tooltip.of(t("draft.tip")));inherit.setTooltip(Tooltip.of(t("draft.tip")));
        populate();refreshList();refreshDetail();
    }
    private Text filterLabel(){return t("catalog."+catalogFilter.name().toLowerCase(Locale.ROOT));}
    private boolean matchesCatalog(Row row,Set<String> configured) {
        return switch(catalogFilter) {
            case ALL -> true;
            case VANILLA -> row.namespace().equals("minecraft");
            case MODDED -> !row.namespace().equals("minecraft");
            case CONFIGURED -> configured.contains(row.id);
        };
    }
    private void populate() {
        all.clear(); Map<String,String> labels=new TreeMap<>();
        if(tab==Tab.MOBS) {
            for(EntityType<?> type:Registries.ENTITY_TYPE) {
                if(type==EntityType.PLAYER)continue;
                String id=Registries.ENTITY_TYPE.getId(type).toString();
                String title=type.getName().getString();
                labels.put(id,title.equals(type.getTranslationKey())?id:title);
            }
            for(String key:Settings.keys(MOB)) if(!key.equals("minecraft:player"))labels.putIfAbsent(key,key);
        } else if(tab==Tab.PLAYERS) {
            for(String key:Settings.keys(PLAYER)) labels.put(key,key);
            if(client!=null && client.world!=null) for(PlayerEntity p:client.world.getPlayers()) {
                if(p!=client.player) {String n=p.getGameProfile().getName(); if(n.matches("[a-zA-Z0-9_]{1,16}")) labels.put(n.toLowerCase(Locale.ROOT),n);}}
        } else {for(String n:Settings.names()) labels.put(n,profileLabel(n));}
        labels.forEach((id,label)->all.add(new Row(id,label)));
        all.sort(Comparator.comparing(Row::label,String.CASE_INSENSITIVE_ORDER).thenComparing(Row::id));
    }
    private void refreshList() {
        if(rowButtons.isEmpty())return;
        filtered.clear(); String find=query.strip().toLowerCase(Locale.ROOT);
        Set<String> configured=tab==Tab.MOBS&&catalogFilter==CatalogFilter.CONFIGURED?Settings.keys(MOB):Set.of();
        for(Row row:all) {
            if(tab==Tab.MOBS&&!matchesCatalog(row,configured))continue;
            if(row.id.toLowerCase(Locale.ROOT).contains(find)||row.label.toLowerCase(Locale.ROOT).contains(find))filtered.add(row);
        }
        if(tab==Tab.MOBS&&!find.isEmpty()) {
            String exact=find.contains(":")?find:"minecraft:"+find;
            filtered.sort(Comparator.comparing(row->!row.id.equals(exact)));
        }
        if(tab==Tab.PLAYERS) {
            String raw=query.strip().toLowerCase(Locale.ROOT);
            try {
                String manualId=Settings.normalizeKey(PLAYER,raw);
                if(all.stream().noneMatch(r->r.id.equals(manualId)))filtered.add(0,new Row(manualId,query.strip()));
            } catch(IllegalArgumentException ignored) {}
        }
        int pages=pages();page=Math.max(0,Math.min(page,pages-1));
        for(int n=0;n<rowButtons.size();n++) {
            int i=page*rowCount+n; ButtonWidget b=rowButtons.get(n);
            b.visible=i<filtered.size(); b.active=b.visible;
            if(b.visible){Row r=filtered.get(i);boolean sel=tab==Tab.PRESETS?r.id.equals(Settings.activeName()):kind!=GROUP&&selected.equals(r.id);
                String label=r.label;
                if(tab==Tab.MOBS&&!r.namespace().equals("minecraft")&&!label.equals(r.id))label+=" · "+r.namespace();
                Integer tint=tab==Tab.PRESETS?null:Settings.rule(tab==Tab.MOBS?MOB:PLAYER,r.id);
                ((DeskControl)b).style(ROW).selected(sel).tint(tint==null?-1:tint);
                b.setMessage(Text.literal(label));
                b.setTooltip(Tooltip.of(tab==Tab.PRESETS&&Settings.hasLocalizedTextureTitle(r.id)?t("texture.preset.tip"):
                        Text.literal(r.label.equals(r.id)?r.id:r.label+"\n"+r.id)));}
        }
        prev.active=page>0;next.active=page+1<pages;
    }
    private int pages() {return Math.max(1,(filtered.size()+rowCount-1)/rowCount);}
    private void movePage(int delta) {page+=delta;refreshList();}
    private void pick(Settings.Kind target,String id) {
        kind=target;selected=id;status=null;refreshList();refreshDetail();setFocused(null);
    }
    private void selectTyped() {
        String q=query.strip();
        if(q.isEmpty())return;
        if(tab==Tab.MOBS) {
            if(!q.contains(":"))q="minecraft:"+q;
            String id=q.toLowerCase(Locale.ROOT);
            if(all.stream().noneMatch(r->r.id.equals(id))) {
                if(filtered.size()==1) {pick(MOB,filtered.get(0).id);return;}
                status=t("error.mob");error=true;return;
            }
        }
        try {String key=Settings.normalizeKey(tab==Tab.MOBS?MOB:PLAYER,q);pick(tab==Tab.MOBS?MOB:PLAYER,key);}
        catch(IllegalArgumentException e){status=t("error.key");error=true;}
    }
    private boolean textureGroupEditor(){return kind==GROUP&&!"players".equals(selected);}
    private boolean dirtyRule(){return picker.dirty()||autoDraft!=autoSaved;}
    private void applyDraft() {
        if(!validHex) {status=t("error.color");error=true;return;}
        if(!dirtyRule()||Settings.readOnly())return;
        change(()->{if(autoDraft)Settings.enableGroupTexture(selected);else Settings.rule(kind,selected,picker.draft());},false);
        if(!error) {populate();refreshList();}
    }
    private void hexEdited(String value) {
        if(writingHex)return;
        status=null;error=false;
        try {
            picker.setRgb(Settings.parseInputColor(value));autoDraft=false;
            validHex=true;status=null;
        } catch(IllegalArgumentException e){validHex=false;}
        refreshControls();
    }
    private void startDraft() {autoDraft=false;status=null;error=false;syncHex();}
    private void syncHex() {
        writingHex=true;
        try {
            Integer value=picker.draft();
            colorBox.setText(value!=null&&value>=0?hex(value):"");
            validHex=true;
        } finally {writingHex=false;}
        refreshControls();
    }
    private void refreshControls() {
        boolean edit=!Settings.readOnly();
        Integer pending=picker.draft();
        boolean autoGroup=textureGroupEditor();
        inherit.setMessage(t(autoGroup?"texture.group":"inherit"));
        inherit.setTooltip(Tooltip.of(t(autoGroup?"texture.group.tip":"draft.tip")));
        ((DeskControl)inherit).style(CHIP).selected(autoGroup&&autoDraft);
        inherit.active=edit&&(autoGroup?!autoDraft:kind!=GROUP&&pending!=null);
        hide.active=edit&&(pending==null||pending>=0);
        setColor.active=edit&&validHex&&dirtyRule();
        for(int i=0;i<swatches.size();i++){ButtonWidget sw=swatches.get(i);sw.active=edit;
            ((DeskControl)sw).selected(Objects.equals(pending,PALETTE[i]));}
        groupControls.forEach((id,b)->b.selected(kind==GROUP&&selected.equals(id)));
        colorBox.setEditable(edit);
    }
    private void refreshDetail() {
        if(colorBox==null)return;
        autoSaved=autoDraft=textureGroupEditor()&&Settings.groupTexture(selected);picker.reset(Settings.rule(kind,selected));syncHex();
    }
    private void trackColor(double mx,double my) {
        if(drag==DragTarget.SV)picker.selectSV(mx-right,my-pickerTop,svWidth,pickerHeight);
        else if(drag==DragTarget.HUE)picker.selectHue(my-pickerTop,pickerHeight);
        startDraft();
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(colorBox!=null&&!Settings.readOnly()&&button==0 && my>=pickerTop&&my<pickerTop+pickerHeight) {
            if(mx>=right&&mx<right+svWidth)drag=DragTarget.SV;
            else if(mx>=hueX&&mx<right+rw)drag=DragTarget.HUE;
            if(drag!=DragTarget.NONE){setFocused(null);trackColor(mx,my);return true;}
        }
        return super.mouseClicked(mx,my,button);
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy) {
        if(button==0&&drag!=DragTarget.NONE){trackColor(mx,my);return true;}
        return super.mouseDragged(mx,my,button,dx,dy);
    }
    @Override public boolean mouseReleased(double mx,double my,int button) {
        if(button==0&&drag!=DragTarget.NONE){trackColor(mx,my);drag=DragTarget.NONE;return true;}
        return super.mouseReleased(mx,my,button);
    }
    private void paintPicker(DrawContext c) {
        int now=picker.rgb();
        c.draw(()->{
            int columns=Math.min(36,svWidth);
            for(int i=0;i<columns;i++) {
                int from=right+i*svWidth/columns,to=right+(i+1)*svWidth/columns;
                int tint=ColorPickerModel.rgb(picker.hue(),i/(float)(columns-1),1.0F);
                c.fillGradient(from,pickerTop,to,pickerTop+pickerHeight,0xFF000000|tint,0xFF000000);
            }
            int strips=Math.min(36,pickerHeight);
            for(int i=0;i<strips;i++) {
                int from=pickerTop+i*pickerHeight/strips,to=pickerTop+(i+1)*pickerHeight/strips;
                c.fill(hueX,from,right+rw,to,0xFF000000|ColorPickerModel.rgb(i/(float)strips,1.0F,1.0F));
            }
            int sx=right+Math.round(picker.saturation()*(svWidth-1));
            int sy=pickerTop+Math.round((1.0F-picker.value())*(pickerHeight-1));
            int hy=pickerTop+Math.round(picker.hue()*(pickerHeight-1));
            c.drawBorder(sx-3,sy-3,7,7,0xFF000000);
            c.drawBorder(sx-2,sy-2,5,5,0xFFFFFFFF);
            c.drawBorder(hueX-1,hy-1,right+rw-hueX+2,3,0xFFFFFFFF);
            int py=pickerTop+pickerHeight+6;
            Integer value=picker.draft();
            c.fill(right,py,right+15,py+14,0xFF141922);
            if(value!=null&&value>=0)c.fill(right+1,py+1,right+14,py+13,0xFF000000|now);
            else {c.fill(right+2,py+6,right+13,py+8,MUTED);}
            c.drawBorder(right,py,15,14,validHex?LINE:0xFFFF9C9C);
        });
    }
    private void createPresets() {
        queryBox=field(x+8,body+10,left-1,18,32,t("findpreset"),query);
        queryBox.setChangedListener(v->{query=v;page=0;refreshList();});
        int yy=body+34;rowCount=Math.max(1,(bottom-25-yy)/19);
        for(int i=0;i<rowCount;i++) {int n=i;
            rowButtons.add(button(x+8,yy+i*19,left-1,18,Text.empty(),()->{int at=page*rowCount+n;
                if(at<filtered.size()) change(()->Settings.select(Settings.names().indexOf(filtered.get(at).id)),true);}));}
        prev=button(x+8,bottom-20,22,18,Text.literal("<"),()->movePage(-1));
        next=button(x+left-15,bottom-20,22,18,Text.literal(">"),()->movePage(1));
        nameBox=field(right,body+22,rw,18,64,t("profilename"),draft);nameBox.setChangedListener(v->{draft=v;confirmDelete=false;});
        button(right,body+45,rw,18,t("duplicate"),()->change(()->{Settings.duplicate(draft);draft="";},true)).active=!Settings.readOnly();
        button(right,body+67,rw,18,t("blank"),()->change(()->{Settings.createEmpty(draft);draft="";},true)).active=!Settings.readOnly();
        button(right,body+89,rw,18,t("rename"),()->change(()->{Settings.rename(draft);draft="";},true)).active=!Settings.readOnly();
        button(right,body+114,rw,18,t(confirmDelete?"confirmdelete":"delete"),()->{
            if(!confirmDelete) {confirmDelete=true;status=t("confirmhint");error=true;rebuild();}
            else change(Settings::delete,true);}).style(DANGER).active=Settings.names().size()>1 && !Settings.readOnly();
        populate();refreshList();
    }
    private void optionPage(OptionPage page){
        if(section!=page){priorTab=null;section=page;changedAt=System.nanoTime();status=null;rebuild();}
    }
    private void openProjectiles(boolean value){
        projectilePage=value;projectilePageIndex=0;status=null;priorTab=null;changedAt=System.nanoTime();rebuild();
    }
    private void createOptions() {
        if(projectilePage){createProjectileOptions();return;}
        OptionPage[] pages=OptionPage.values();
        int total=w-16,n=pages.length;
        for(OptionPage p:pages){
            int i=p.ordinal(),bx=x+8+i*total/n,ww=x+8+(i+1)*total/n-bx-2;
            Text full=t("section."+key(p));
            Text label=textRenderer.getWidth(full)<=ww-6?full:t("section."+key(p)+".short");
            DeskControl b=button(bx,body,ww,18,label,()->optionPage(p)).style(CHIP).selected(section==p);
            b.setTooltip(Tooltip.of(full));
        }
        int xx=x+8, yy=body+26, col=left-1;boolean edit=!Settings.readOnly();
        switch(section){
            case DISPLAY -> {
                Settings.DisplayMode[] modes={Settings.DisplayMode.AUTO,Settings.DisplayMode.NATIVE,Settings.DisplayMode.SHADER,Settings.DisplayMode.MARKER};
                for(int i=0;i<modes.length;i++){
                    Settings.DisplayMode m=modes[i];String key="mode."+key(m);
                    int half=col/2, bx=xx+(i%2)*(half+1);
                    DeskControl b=button(bx,yy+15+(i/2)*21,i%2==0?half-1:col-half-1,19,t(key),()->change(()->Settings.displayMode(m),true))
                            .style(CHIP).selected(Settings.displayMode()==m);
                    b.active=edit;b.setTooltip(Tooltip.of(t(key+".tip")));
                }
                boolean compact=bottom-body<167;
                int layerY=yy+(compact?70:71), step=compact?17:23, height=compact?16:20;
                toggle(xx,layerY,col,height,"highlight",Settings.enabled(),()->Settings.enabled(!Settings.enabled()),edit);
                toggle(xx,layerY+step,col,height,"names",Settings.showNames(),()->Settings.showNames(!Settings.showNames()),edit);
                toggle(xx,layerY+2*step,col,height,"health.hearts",Settings.showHealthHearts(),()->Settings.showHealthHearts(!Settings.showHealthHearts()),edit);
                // The visibility tab is always available. Keep the extra shortcut only when there is room.
                if(bottom-body>=238)button(right,bottom-24,rw,19,t("invisible.open"),()->optionPage(OptionPage.VISIBILITY))
                    .setTooltip(Tooltip.of(t("invisible.open.tip")));
                String server=client!=null&&!client.isInSingleplayer()&&client.getCurrentServerEntry()!=null?client.getCurrentServerEntry().address:null;
                DeskControl mp=toggle(right,yy+15,rw,"server",Settings.serverAllowed(server),()->Settings.allowServer(server,!Settings.serverAllowed(server)),edit&&server!=null&&!server.isBlank());
                mp.setTooltip(Tooltip.of(server==null?t("mponly"):Text.literal(server)));
            }
            case VISIBILITY -> {
                toggle(xx,yy+15,col,"invisible.mobs",Settings.showInvisibleMobs(),()->Settings.showInvisibleMobs(!Settings.showInvisibleMobs()),edit);
                toggle(xx,yy+39,col,"invisible.players",Settings.showInvisiblePlayers(),()->Settings.showInvisiblePlayers(!Settings.showInvisiblePlayers()),edit);
                toggle(right,yy+15,rw,"invisible.override",Settings.invisibleColorEnabled(),()->Settings.invisibleColorEnabled(!Settings.invisibleColorEnabled()),edit);
                colorEdit(right,yy+39,rw,"invisible.color",Settings.invisibleColor(),Settings::invisibleColor,edit);
                toggle(right,yy+77,rw,"invisible.tag",Settings.invisibleNameSuffix(),()->Settings.invisibleNameSuffix(!Settings.invisibleNameSuffix()),edit);
            }
            case RANGE -> {
                rangeEditor(RangeTarget.HIGHLIGHT,xx,yy+16,col,edit);
                int half=rw/2;
                rangeTab(RangeTarget.LABELS,right,yy,half-1,"range.tab.labels");
                rangeTab(RangeTarget.HEARTS,right+half+1,yy,rw-half-1,"range.tab.hearts");
                boolean names=detailRange==RangeTarget.LABELS, linked=names?Settings.labelRangeLinked():Settings.healthRangeLinked();
                toggle(right,yy+21,rw,names?"linked":"range.hearts.linked",linked,
                        ()->{if(names)Settings.labelRangeLinked(!linked);else Settings.healthRangeLinked(!linked);},edit);
                if(!linked)rangeEditor(detailRange,right,yy+45,rw,edit);
            }
            case GUIDES -> {
                toggle(xx,yy+16,col,"melee",Settings.meleeIndicator(),()->Settings.meleeIndicator(!Settings.meleeIndicator()),edit);
                colorEdit(xx,yy+42,col,"color.melee",Settings.meleeColor(),Settings::meleeColor,edit);
                button(right,yy+16,rw,20,t("projectiles.open",Settings.projectileCount(),PROJECTILES.size()),()->openProjectiles(true))
                    .setTooltip(Tooltip.of(t("projectiles.open.tip")));
                colorEdit(right,yy+42,rw,"color.projectile",Settings.bowColor(),Settings::bowColor,edit);
            }
            case APPEARANCE -> {
                Settings.MenuLayout[] layouts=Settings.MenuLayout.values();
                for(int i=0;i<layouts.length;i++) {
                    Settings.MenuLayout layout=layouts[i];
                    DeskControl b=button(xx,yy+15+i*21,col,19,t("layout."+key(layout)),()->change(()->Settings.menuLayout(layout),true))
                            .style(CHIP).selected(Settings.menuLayout()==layout);b.active=edit;
                    b.setTooltip(Tooltip.of(t("layout."+key(layout)+".tip")));
                }
                toggle(xx,yy+85,col,"motion",Settings.menuAnimations(),()->Settings.menuAnimations(!Settings.menuAnimations()),edit);
                colorEdit(right,yy+15,rw,"color.ui",Settings.accentColor(),Settings::accentColor,edit);
                for(int i=0;i<DeskColorEditor.QUICK.length;i++){
                    int value=DeskColorEditor.QUICK[i];int bw=rw/4,bx=right+bw*(i%4);
                    DeskControl b=button(bx,yy+39+17*(i/4),bw-2,16,Text.literal(hex(value)),()->change(()->Settings.accentColor(value),true));
                    b.style(COLOR).tint(value).selected(Settings.accentColor()==value);b.active=edit;b.setTooltip(Tooltip.of(Text.literal(hex(value))));
                }
            }
        }
    }
    private boolean projectilePager(){return projectilePageSize<PROJECTILES.size();}
    private int projectilePages(){return (PROJECTILES.size()+projectilePageSize-1)/projectilePageSize;}
    private void stepProjectiles(int by){
        int nextIndex=Math.max(0,Math.min(projectilePageIndex+by,projectilePages()-1));
        if(nextIndex!=projectilePageIndex){projectilePageIndex=nextIndex;rebuild();}
    }
    private void createProjectileOptions(){
        button(x+8,body,Math.min(95,left-1),18,t("projectiles.back"),()->openProjectiles(false)).style(CHIP);
        int start=body+38,available=bottom-start-1, allRows=(PROJECTILES.size()+1)/2;
        boolean paging=available<allRows*17;
        int rows=paging?Math.max(1,(available-21)/17):allRows;
        int step=Math.max(17,Math.min(24,(available-(paging?21:0))/rows));
        projectilePageSize=rows*2;
        projectilePageIndex=Math.min(projectilePageIndex,projectilePages()-1);
        int from=projectilePageIndex*projectilePageSize,to=Math.min(PROJECTILES.size(),from+projectilePageSize);
        for(int i=from;i<to;i++){
            int at=i-from;
            Settings.Projectile kind=PROJECTILES.get(i);
            String name="projectile."+key(kind);
            toggle((at%2==0?x+8:right),start+at/2*step,at%2==0?left-1:rw,step-1,
                    name,Settings.projectileEnabled(kind),()->Settings.projectileEnabled(kind,!Settings.projectileEnabled(kind)),!Settings.readOnly());
        }
        projectileRowsEnd=start+((to-from+1)/2)*step;
        if(projectilePager()){
            DeskControl back=button(x+8,bottom-18,24,17,Text.literal("‹"),()->stepProjectiles(-1));
            back.active=projectilePageIndex>0;back.setTooltip(Tooltip.of(t("previous")));
            DeskControl more=button(x+w-32,bottom-18,24,17,Text.literal("›"),()->stepProjectiles(1));
            more.active=projectilePageIndex+1<projectilePages();more.setTooltip(Tooltip.of(t("next")));
        }
    }
    private void paintProjectiles(DrawContext c){
        int titleX=x+14+Math.min(95,left-1);
        Text count=t("projectiles.count",Settings.projectileCount(),PROJECTILES.size());
        int countX=x+w-9-textRenderer.getWidth(count);
        line(c,t("projectiles.title"),titleX,body+5,countX-titleX-4,DeskControl.accent());
        line(c,count,countX,body+5,x+w-countX,MUTED);
        line(c,t("projectiles.hint"),x+9,body+24,w-18,MUTED);
        if(projectilePager())
            c.drawCenteredTextWithShadow(textRenderer,(projectilePageIndex+1)+" / "+projectilePages(),x+w/2,bottom-14,MUTED);
        if(projectileRowsEnd+19<bottom-(projectilePager()?20:0))
            wrapped(c,"projectiles.detail",x+9,projectileRowsEnd+8,w-18,bottom-(projectilePager()?22:2));
    }
    private static String key(Enum<?> v){return v.name().toLowerCase(Locale.ROOT);}
    private void colorEdit(int xx,int yy,int ww,String label,int value,DeskColorEditor.Save save,boolean edit) {
        Runnable action=()->{if(client!=null)client.setScreen(new DeskColorEditor(this,t(label),value,save));};
        DeskControl chip=button(xx,yy,24,20,t(label),action).style(COLOR).tint(value);chip.active=edit;
        DeskControl b=button(xx+26,yy,ww-26,20,Text.literal(hex(value)+"  ›"),action);b.active=edit;b.setTooltip(Tooltip.of(t(label)));
    }
    private void rangeTab(RangeTarget target,int xx,int yy,int width,String label){
        DeskControl tab=button(xx,yy,width,18,t(label),()->{
            if(detailRange!=target){detailRange=target;status=null;rebuild();}
        }).style(CHIP).selected(detailRange==target);
        tab.setTooltip(Tooltip.of(t(label+".tip")));
    }
    private void rangeEditor(RangeTarget target,int xx,int yy,int width,boolean edit){
        boolean chunks=target.chunks();
        int hw=width/2;
        DeskControl blocks=button(xx,yy,hw-1,19,t("distance.blocks"),()->change(()->target.setMode(Settings.DistanceMode.BLOCKS),true)).style(CHIP).selected(!chunks);
        DeskControl chunk=button(xx+hw+1,yy,width-hw-1,19,t("unit.chunks"),()->change(()->target.setMode(Settings.DistanceMode.CHUNKS),true)).style(CHIP).selected(chunks);
        blocks.active=edit;chunk.active=edit;
        blocks.setTooltip(Tooltip.of(t(target.blockTip())));chunk.setTooltip(Tooltip.of(t("distance.chunkstip")));
        int current=target.radius(),step=chunks?1:8,max=target.maximum(),min=target.minimum();
        int stepWidth=20, ok=Math.min(38,width/4), fieldWidth=width-2*stepWidth-ok-8,fy=yy+22;
        button(xx,fy,stepWidth,19,Text.literal("−"),()->change(()->target.setRadius(Math.max(min,current-step)),true)).active=edit&&current>min;
        TextFieldWidget box=field(xx+stepWidth+3,fy+1,fieldWidth,17,3,t(chunks?"distance.chunks":"distance.blocks"),Integer.toString(current));
        rangeFields.put(target,box);
        box.setEditable(edit);
        button(xx+stepWidth+fieldWidth+6,fy,stepWidth,19,Text.literal("+"),()->change(()->target.setRadius(Math.min(max,current+step)),true)).active=edit&&current<max;
        button(xx+width-ok,fy,ok,19,t("apply"),()->applyRange(target)).style(PRIMARY).active=edit;
    }
    private DeskControl toggle(int xx,int yy,int ww,String key,boolean on,Change changeValue,boolean editable) {
        return toggle(xx,yy,ww,20,key,on,changeValue,editable);
    }
    private DeskControl toggle(int xx,int yy,int ww,int height,String key,boolean on,Change changeValue,boolean editable) {
        DeskControl b=button(xx,yy,ww,height,t(key),()->change(changeValue,true)).style(SWITCH).selected(on);
        b.active=editable;b.setTooltip(Tooltip.of(t(key+".tip",t(on?"on":"off"))));return b;
    }
    private void applyRange(RangeTarget target){
        String value=rangeFields.get(target).getText().strip();
        try{
            int radius=Integer.parseInt(value);
            if(radius<target.minimum()||radius>target.maximum())throw new NumberFormatException();
            change(()->target.setRadius(radius),true);
        }catch(NumberFormatException e){error=true;status=t(target.invalid());}
    }
    @Override public void tick() {if(queryBox!=null)queryBox.tick();if(colorBox!=null)colorBox.tick();if(nameBox!=null)nameBox.tick();rangeFields.values().forEach(TextFieldWidget::tick);}
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(projectilePage&&key==GLFW.GLFW_KEY_ESCAPE){openProjectiles(false);return true;}
        if(projectilePage&&projectilePager()&&(key==GLFW.GLFW_KEY_PAGE_UP||key==GLFW.GLFW_KEY_PAGE_DOWN)){
            stepProjectiles(key==GLFW.GLFW_KEY_PAGE_UP?-1:1);return true;
        }
        if(hasControlDown()&&key==GLFW.GLFW_KEY_F&&queryBox!=null){setFocused(queryBox);queryBox.setFocused(true);return true;}
        if(hasControlDown()&&key>=GLFW.GLFW_KEY_1&&key<=GLFW.GLFW_KEY_4){changeTab(Tab.values()[key-GLFW.GLFW_KEY_1]);return true;}
        if(key==GLFW.GLFW_KEY_RIGHT_SHIFT && !(getFocused() instanceof TextFieldWidget)){close();return true;}
        if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER) {
            if(getFocused()==colorBox&&colorBox!=null){applyDraft();return true;}
            for(var field:rangeFields.entrySet())if(getFocused()==field.getValue()){applyRange(field.getKey());return true;}
            if(getFocused()==queryBox && queryBox!=null && (tab==Tab.MOBS||tab==Tab.PLAYERS)){selectTyped();return true;}
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean mouseScrolled(double mx,double my,double delta) {
        if(projectilePage&&projectilePager()&&mx>=x+5&&mx<=x+w-5&&my>=body+35&&my<=bottom&&delta!=0){
            stepProjectiles(delta>0?-1:1);return true;
        }
        if(!rowButtons.isEmpty()&&mx>=x+7&&mx<=x+8+left&&my>=body+20&&my<=bottom&&delta!=0) {movePage(delta>0?-1:1);return true;}
        return super.mouseScrolled(mx,my,delta);
    }
    private String clip(String value,int max) {
        if(max<=0)return "";
        return textRenderer.getWidth(value)<=max?value:textRenderer.trimToWidth(value,Math.max(0,max-textRenderer.getWidth("…")))+"…";
    }
    private void line(DrawContext c,Text text,int xx,int yy,int max,int rgb) {
        c.drawText(textRenderer,clip(text.getString(),max),xx,yy,rgb,false);
    }
    private int wrapped(DrawContext c,String key,int x,int y,int width,int until){
        for(OrderedText l:textRenderer.wrapLines(t(key),width)){if(y+9>until)break;c.drawText(textRenderer,l,x,y,MUTED,false);y+=11;}
        return y;
    }
    /** A diagram of the rendering styles, not a second render of world entities. */
    private void paintStyleSample(DrawContext c){
        int px=x+9, py=body+173, ww=left-3, hh=bottom-py-5;
        int bh=Math.min(78,hh);
        c.fill(px,py,px+ww,py+bh,0xFF171922);
        for(int i=px+8;i<px+ww-7;i+=10)for(int j=py+6;j<py+bh-4;j+=10)c.fill(i,j,i+1,j+1,0xFF323340);
        line(c,t("sample"),px+5,py+4,ww-10,MUTED);
        boolean marker=Settings.displayMode()==Settings.DisplayMode.MARKER;
        boolean fill=Settings.displayMode()==Settings.DisplayMode.SHADER;
        int cx=px+ww/2, by=py+bh-25;
        int main=Settings.enabled()?DeskControl.accent():LINE, middle=fill?0xFF896ABA:0xFF3B3D4E,elseEdge=marker?0xFF555665:main;
        int[][] parts={{-20,4,8,15},{-3,4,8,15},{-20,0,29,13},{4,-6,16,15},{16,1,7,5}};
        for(int[] part:parts){int a=cx+part[0],b=by+part[1];c.fill(a,b,a+part[2],b+part[3],middle);c.drawBorder(a,b,part[2],part[3],elseEdge);}
        c.fill(cx+14,by-2,cx+16,by,DeskControl.INK);
        int spot=by-11;
        if(marker&&Settings.enabled())c.fill(cx+9,spot-3,cx+12,spot,main);
        if(Settings.showNames()&&Settings.enabled()){
            String name=EntityType.PIG.getName().getString();
            int nw=textRenderer.getWidth(name);
            c.fill(cx-nw/2-3,spot-12,cx+(nw+1)/2+3,spot-2,0xFF282834);
            c.drawText(textRenderer,name,cx-nw/2,spot-11,TEXT,false);
        }
    }
    private void mark(DrawContext c,int px,int py){
        c.fill(px,py,px+17,py+17,DeskControl.accent());
        c.fill(px+3,py+5,px+5,py+13,PANEL);c.fill(px+5,py+4,px+7,py+7,PANEL);
        c.fill(px+7,py+6,px+10,py+9,PANEL);c.fill(px+10,py+4,px+12,py+7,PANEL);
        c.fill(px+12,py+5,px+14,py+13,PANEL);
    }
    @Override public void render(DrawContext c,int mx,int my,float delta) {
        renderBackground(c);
        c.fill(frameX+2,y+3,frameX+frameW+2,y+h+3,0x77000000);
        c.fill(frameX,y,frameX+frameW,y+h,PANEL);
        c.drawBorder(frameX,y,frameW,h,LINE);
        // Flat instrument panel: violet identity, neutral control surfaces, sage live indicator.
        if(rail) {
            c.fill(frameX+1,y+1,x,y+h-1,0xFF1A1925);
            c.fill(x-1,y+1,x,y+h-1,LINE);
            mark(c,frameX+8,y+12);
            line(c,Text.literal("MentalityGM"),frameX+28,y+11,x-frameX-29,TEXT);
            line(c,t("studio"),frameX+29,y+22,x-frameX-31,MUTED);
            line(c,t("nav"),frameX+9,y+40,x-frameX-12,MUTED);
            if(h>=260){c.fill(frameX+8,bottom-19,x-8,bottom-18,LINE);
                line(c,t("profile"),frameX+9,bottom-12,x-frameX-12,MUTED);
                line(c,Text.literal(profileLabel(Settings.activeName())),frameX+9,bottom,x-frameX-12,TEXT);}
            line(c,Text.literal("GM / 08"),frameX+9,y+h-17,x-frameX-12,DeskControl.accent());
            line(c,t("tab."+tab.name().toLowerCase(Locale.ROOT)),x+9,y+10,w/2,TEXT);
            line(c,t("desc."+tab.name().toLowerCase(Locale.ROOT)),x+9,y+25,w-18,MUTED);
        } else {
            mark(c,x+8,y+6);line(c,Text.literal("MentalityGM"),x+29,y+11,w/2,TEXT);
        }
        String profile=clip(profileLabel(Settings.activeName()),Math.max(38,w/3-22));
        int bw=textRenderer.getWidth(profile),bx=x+w-bw-24;
        c.fill(bx,y+8,x+w-8,y+21,0xFF2C2F36);
        c.fill(bx+4,y+12,bx+7,y+16,Settings.enabled()?DeskControl.LIVE:MUTED);
        c.drawText(textRenderer,profile,bx+10,y+11,TEXT,false);
        if(projectilePage)c.fill(x+5,body-3,x+w-5,bottom+1,SURFACE);
        else{c.fill(x+5,body-3,x+left+11,bottom+1,SURFACE);c.fill(right-3,body-3,x+w-5,bottom+1,SURFACE);}
        c.fill(x+5,bottom+3,x+w-5,bottom+4,LINE);
        if(tab==Tab.MOBS||tab==Tab.PLAYERS){

            String idOrGroup=kind==GROUP?t("group."+selected).getString():selected;
            String selectedLabel=kind==MOB?all.stream().filter(r->r.id.equals(selected)).map(Row::label).findFirst().orElse(selected):idOrGroup;
            line(c,Text.literal(selectedLabel),right,body+24,rw,TEXT);
            Integer pending=picker.draft();
            Text mode=autoDraft?t("texture.state"):pending==null?t("state.inherit"):(pending<0?t("state.hidden"):Text.literal(hex(pending)));
            int textWidth=rw;
            if(kind==MOB&&selected.contains(":")) textWidth=rw/2;
            line(c,mode,right,body+36,textWidth,dirtyRule()?DeskControl.accent():MUTED);
            if(textWidth<rw) line(c,Text.literal(selected),right+textWidth,body+36,rw-textWidth,MUTED);
            paintPicker(c);
        } else if(tab==Tab.PRESETS) {

            line(c,t("preset.edit"),right,body+8,rw,TEXT);
        } else if(projectilePage) {
            paintProjectiles(c);
        } else {
            int xx=x+9, yy=body+26;
            switch(section){
                case DISPLAY -> {
                    line(c,t("desk.style"),xx,yy+3,left-3,DeskControl.accent());
                    line(c,t("desk.layers"),xx,yy+59,left-3,DeskControl.accent());
                    line(c,t("desk.access"),right,yy+3,rw,DeskControl.accent());
                    int limit=bottom-(bottom-body>=238?28:3);
                    int after=wrapped(c,"mpnotice",right,yy+42,rw-4,limit);
                    if(limit-after>=44){
                        line(c,t("style.hint"),right,after+8,rw,DeskControl.accent());
                        wrapped(c,"mode."+key(Settings.displayMode())+".tip",right,after+21,rw-4,limit);
                    }
                    if(bottom-body>=238)paintStyleSample(c);
                }
                case VISIBILITY -> {
                    line(c,t("invisible.who"),xx,yy+3,left-3,DeskControl.accent());
                    line(c,t("invisible.style"),right,yy+3,rw,DeskControl.accent());
                    boolean compact=bottom-yy<148;
                    wrapped(c,compact?"invisible.who.short":"invisible.who.hint",xx,yy+68,left-4,bottom-3);
                    line(c,t("invisible.names"),right,yy+65,rw,DeskControl.accent());
                    String hint=Settings.showNames()?"invisible.tag.hint":"invisible.tag.namesoff";
                    wrapped(c,compact?hint+".short":hint,right,yy+104,rw-4,bottom-3);
                }
                case RANGE -> {
                    line(c,t("range.entities"),xx,yy+3,left-3,DeskControl.accent());
                    wrapped(c,Settings.distanceMode()==Settings.DistanceMode.CHUNKS?"distance.chunkstip":"distance.blockstip",xx,yy+65,left-4,bottom-3);
                    boolean names=detailRange==RangeTarget.LABELS, linked=names?Settings.labelRangeLinked():Settings.healthRangeLinked();
                    String hint=names?(linked?"range.linked.hint":"range.custom.hint"):(linked?"range.hearts.linked.hint":"range.hearts.custom.hint");
                    if(bottom-yy<148)hint+=".short";
                    wrapped(c,hint,right,yy+(linked?50:93),rw-4,bottom-3);
                }
                case GUIDES -> {
                    line(c,t("guides.melee"),xx,yy+3,left-3,DeskControl.accent());
                    line(c,t("guides.projectiles"),right,yy+3,rw,DeskControl.accent());
                    wrapped(c,"guide.melee.hint",xx,yy+69,left-4,bottom-3);
                    wrapped(c,"guide.projectiles.hint",right,yy+69,rw-4,bottom-3);
                }
                case APPEARANCE -> {
                    line(c,t("theme.layout"),xx,yy+3,left-3,DeskControl.accent());
                    line(c,t("theme.accent"),right,yy+3,rw,DeskControl.accent());
                    wrapped(c,bottom-yy<148?"theme.accent.short":"theme.accent.hint",right,yy+79,rw-4,bottom-3);
                    if(yy+124<bottom)wrapped(c,"layout.sidebar.tip",xx,yy+113,left-4,bottom-3);
                }
            }
        }
        if(tab==Tab.PRESETS&&bottom-body>=182){
            int sy=bottom-33;boolean auto=Settings.GROUPS.stream().anyMatch(Settings::groupTexture);
            line(c,t(auto?"texture.fallbacks":"group.colors"),right,sy,rw,DeskControl.accent());
            if(auto&&sy>=body+174)wrapped(c,"texture.preset.hint",right,body+144,rw,sy-4);
            for(int i=0;i<Settings.GROUPS.size();i++){
                Integer col=Settings.rule(GROUP,Settings.GROUPS.get(i));int slot=rw/4;
                c.fill(right+i*slot,sy+13,right+(i+1)*slot-2,sy+19,col==null||col<0?LINE:0xFF000000|col);
            }
        }
        if(!rowButtons.isEmpty()){
            c.drawCenteredTextWithShadow(textRenderer,(page+1)+" / "+pages(),x+8+left/2,bottom-15,MUTED);
            if(filtered.isEmpty()){int yy=body+(tab==Tab.PRESETS?36:tab==Tab.MOBS?69:51);line(c,t("empty"),x+10,yy,left-5,MUTED);}
        }
        Text foot=Settings.readOnly()?t("error.readonly"):status!=null?status:colorBox!=null&&(!validHex||dirtyRule())?t(validHex?"draft.tip":"error.color"):t("hint");
        line(c,foot,x+9,y+h-18,w-80,Settings.readOnly()||(status!=null&&error || colorBox!=null&&!validHex)?0xFFFF9C9C:status==null?MUTED:DeskControl.accent());
        super.render(c,mx,my,delta);
        if(Settings.menuAnimations()){
            float t=Math.min(1f,(System.nanoTime()-changedAt)/180000000f);
            if(t<1){
                float remaining=(1-t)*(1-t);
                int top=tab==Tab.OPTIONS?body+22:body-3;
                c.fill(x+5,top,x+w-5,bottom+1,(Math.round(155*remaining)<<24)|(PANEL&0xFFFFFF));
                if(priorTab!=null){
                    float slot=tab.ordinal()+(priorTab.ordinal()-tab.ordinal())*remaining;
                    if(rail){int ny=Math.round(y+55+26*slot);c.fill(frameX+6,ny+3,frameX+8,ny+20,DeskControl.accent());}
                    else {int nx=Math.round(x+8+(w-16)*slot/4f);c.fill(nx+2,y+45,nx+(w-16)/4-4,y+47,DeskControl.accent());}
                }
            }
        }
    }
}
