package com.mentality.glowingmobs;

import java.io.IOException;
import java.io.Reader;
import java.io.InputStreamReader;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.DosFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.text.Normalizer;
import java.util.function.Consumer;
import java.util.logging.Logger;

/** Client-only preferences. All writes are published atomically before a new policy is used. */
public final class Settings {
    private Settings() {}
    public static final List<String> GROUPS = List.of("passive", "hostile", "neutral", "players");
    public static final int MAX_PROFILES = 33, MAX_RULES = 512;
    public static final int MIN_BLOCK_RADIUS = 8, MAX_BLOCK_RADIUS = 256, MAX_CHUNK_RADIUS = 16;
    public static final int MIN_LABEL_BLOCK_RADIUS=1;
    static final String EXACT_ENTITY_CATEGORY = "other";
    private static final int DEFAULT_BLOCK_RADIUS = 64, DEFAULT_CHUNK_RADIUS = 4;
    private static final int GREEN=0x59E391, RED=0xFF606B, AMBER=0xFFBE60, WHITE=0xFFFFFF;
    private static final long FILE_LIMIT = 4L * 1024 * 1024;
    static final String TEXTURE_TEMPLATE="Texture colors";
    private static final List<String> MOB_GROUPS=List.of("passive","hostile","neutral");
    static final String CONFIG_NAME="mentalitygm.properties", LEGACY_CONFIG_NAME="mentalitygl.properties";
    private static Path file;
    private static volatile State state = defaults();
    private static volatile boolean protectedFile;

    public enum Kind { GROUP, MOB, PLAYER }
    public enum DistanceMode { BLOCKS, CHUNKS }
    /** Client-side direct-hit predictions. BOW retains the original format-1 property for compatibility. */
    public enum Projectile {
        BOW, CROSSBOW_ARROW, CROSSBOW_FIREWORK, TRIDENT, SNOWBALL, EGG, ENDER_PEARL,
        SPLASH_POTION, LINGERING_POTION, EXPERIENCE_BOTTLE, FISHING_BOBBER;
        String configKey(){return this==BOW?"bowIndicator":"projectile."+name().toLowerCase(Locale.ROOT);}
    }
    public enum MenuLayout { AUTO, SIDEBAR, TABS }
    public enum DisplayMode { AUTO, NATIVE, SHADER, MARKER;
        public DisplayMode next() {
            return switch(this) { case AUTO -> NATIVE; case NATIVE -> SHADER; case SHADER -> MARKER; case MARKER -> AUTO; };
        }
    }
    /** Inherit = missing map entry, explicitly hidden = -1, otherwise exact 24-bit RGB. */
    private static final class Profile {
        String name;
        // Behavior is explicit and independent of a mutable/display-localized profile name.
        boolean localizedTextureTitle;
        final Set<String> textureGroups=new TreeSet<>();
        final Map<String,Integer> groups = new LinkedHashMap<>(), mobs = new TreeMap<>(), players = new TreeMap<>();
        Profile(String name) { this.name=name; }
        Profile copy() { Profile p=new Profile(name);p.localizedTextureTitle=localizedTextureTitle;p.textureGroups.addAll(textureGroups); p.groups.putAll(groups); p.mobs.putAll(mobs); p.players.putAll(players); return p; }
        Map<String,Integer> map(Kind k) { return switch(k) { case GROUP -> groups; case MOB -> mobs; case PLAYER -> players; }; }
    }
    private static final class State {
        boolean enabled=true, showNames, showHealthHearts, showInvisibleMobs, labelRangeLinked=true, menuAnimations=true, meleeIndicator;
        final EnumSet<Projectile> projectiles=EnumSet.noneOf(Projectile.class);
        boolean showInvisiblePlayers, invisibleColorEnabled, invisibleNameSuffix;
        int invisibleColor=0xB88BFF;
        int labelDistance=32, labelChunkRadius=2, accentColor=0xCAB6FF, meleeColor=0xFFD166, bowColor=0x48E5FF;
        DistanceMode labelDistanceMode=DistanceMode.BLOCKS;
        boolean healthRangeLinked=true;
        int healthDistance=32, healthChunkRadius=2;
        DistanceMode healthDistanceMode=DistanceMode.BLOCKS;
        MenuLayout menuLayout=MenuLayout.AUTO;
        DisplayMode displayMode=DisplayMode.AUTO;
        DistanceMode distanceMode=DistanceMode.BLOCKS;
        final Set<String> allowedServers=new TreeSet<>();
        int distance=DEFAULT_BLOCK_RADIUS, chunkRadius=DEFAULT_CHUNK_RADIUS, active;
        final List<Profile> profiles=new ArrayList<>();
        Profile current() { return profiles.get(active); }
        State copy() { State s=new State(); s.enabled=enabled; s.showNames=showNames; s.showHealthHearts=showHealthHearts; s.showInvisibleMobs=showInvisibleMobs;
            s.showInvisiblePlayers=showInvisiblePlayers; s.invisibleColorEnabled=invisibleColorEnabled;
            s.invisibleColor=invisibleColor; s.invisibleNameSuffix=invisibleNameSuffix;
            s.labelRangeLinked=labelRangeLinked; s.labelDistanceMode=labelDistanceMode; s.labelDistance=labelDistance; s.labelChunkRadius=labelChunkRadius;
            s.healthRangeLinked=healthRangeLinked; s.healthDistanceMode=healthDistanceMode; s.healthDistance=healthDistance; s.healthChunkRadius=healthChunkRadius;
            s.menuAnimations=menuAnimations; s.menuLayout=menuLayout; s.accentColor=accentColor;
            s.meleeIndicator=meleeIndicator; s.meleeColor=meleeColor; s.projectiles.addAll(projectiles); s.bowColor=bowColor; s.displayMode=displayMode; s.distanceMode=distanceMode; s.allowedServers.addAll(allowedServers); s.distance=distance; s.chunkRadius=chunkRadius; s.active=active;
            for (Profile p:profiles) s.profiles.add(p.copy()); return s; }
    }
    private static State defaults() {
        State s = new State();
        for(String name : List.of("Classic","Fauna","Hostiles","Players")) {
            Profile p=new Profile(name);
            p.groups.put("passive", name.equals("Classic") || name.equals("Fauna") ? GREEN:-1);
            p.groups.put("hostile", name.equals("Classic") || name.equals("Hostiles") ? RED:-1);
            p.groups.put("neutral", name.equals("Fauna") ? AMBER:-1);
            p.groups.put("players", name.equals("Classic") || name.equals("Players") ? WHITE:-1);
            s.profiles.add(p);
        }
        addTextureTemplate(s);
        return s;
    }

    static int defaultGroupRgb(String category){
        return switch(category){case "passive"->GREEN;case "hostile"->RED;case "neutral"->AMBER;case "players"->WHITE;default->throw invalid("key");};
    }
    private static boolean nameInUse(State s,String name){return s.profiles.stream().anyMatch(p->p.name.equalsIgnoreCase(name));}
    private static void addTextureTemplate(State s){
        String suffix="";
        for(int n=2;nameInUse(s,TEXTURE_TEMPLATE+suffix)||nameInUse(s,"Цвет текстуры"+suffix);n++)suffix=" ("+n+")";
        Profile p=new Profile(TEXTURE_TEMPLATE+suffix);p.localizedTextureTitle=true;
        for(String g:GROUPS)p.groups.put(g,defaultGroupRgb(g));
        p.textureGroups.addAll(MOB_GROUPS);s.profiles.add(p);
    }
    static boolean hasLocalizedTextureTitle(String name){
        return state.profiles.stream().anyMatch(p->p.localizedTextureTitle&&p.name.equals(name));
    }
    static boolean groupTexture(String category){return category!=null&&state.current().textureGroups.contains(category);}
    /** Invoke after color() passes all selection and access gates. Players and nonliving entities use explicit rules only or their normal player color. */
    static boolean usesTextureColor(String entityId,String nickname,String category){
        Profile p=state.current();
        return entityId!=null&&category!=null&&p.textureGroups.contains(category)&&!p.mobs.containsKey(entityId);
    }
    static void enableGroupTexture(String category) throws IOException{
        if(!MOB_GROUPS.contains(category))throw invalid("key");
        edit(s->{Profile p=s.current();p.groups.put(category,defaultGroupRgb(category));p.textureGroups.add(category);});
    }

    /** New file always wins, even if it is malformed. Legacy fallback is never an edit target. */
    static synchronized void loadConfigDir(Path directory) {
        Path current=directory.resolve(CONFIG_NAME).toAbsolutePath(), old=directory.resolve(LEGACY_CONFIG_NAME);
        if(!Files.notExists(current,LinkOption.NOFOLLOW_LINKS) || Files.notExists(old,LinkOption.NOFOLLOW_LINKS)) {
            load(current);return;
        }

        State imported;
        byte[] bytes;
        try {
            bytes=readConfig(old);imported=decodeBytes(bytes);
            if(!isEditable(old)){
                if(!Files.notExists(current,LinkOption.NOFOLLOW_LINKS)){load(current);return;}
                protect(current,imported,"Old configuration is read-only; using it without writing or copying.");return;
            }
        } catch(IOException|RuntimeException bad) {
            if(!Files.notExists(current,LinkOption.NOFOLLOW_LINKS)){load(current);return;}
            protect(current,null,"Old configuration could not be read safely. It has not been changed.");return;
        }
        try {
            publishCopy(current,bytes);
        } catch(IOException|UnsupportedOperationException|SecurityException unavailable) {
            // Another client may have installed the new configuration while we were copying.
            if(Files.notExists(current,LinkOption.NOFOLLOW_LINKS)){
                protect(current,imported,"Cannot safely migrate the old configuration. Using it read-only; close the game and copy the file manually if needed.");
                return;
            }
        }
        load(current);
    }

    /** Publish only complete bytes, never replace an existing target. COPY/CREATE_NEW directly
     * to the destination leaves a partial file after a crash. ATOMIC_MOVE alone may replace a
     * racing destination even without REPLACE_EXISTING. Same-directory hardlink creation makes
     * the final name appear once, no-replace. No hardlink to the user's ORIGINAL file is made. */
    static void publishCopy(Path current,byte[] bytes) throws IOException {
        Path tmp=Files.createTempFile(current.getParent(),"mentalitygm-migrate-",".tmp");
        try {
            try(FileChannel ch=FileChannel.open(tmp,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)){
                ByteBuffer buffer=ByteBuffer.wrap(bytes);while(buffer.hasRemaining())ch.write(buffer);ch.force(true);
            }
            Files.createLink(current,tmp);
        } finally {Files.deleteIfExists(tmp);}
    }

    private static byte[] readConfig(Path path) throws IOException {
        var attr=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
        if(!attr.isRegularFile() || attr.size()>FILE_LIMIT)throw new IOException("invalid configuration size or type");
        byte[] bytes;
        try(var in=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)){
            bytes=in.readNBytes((int)FILE_LIMIT+1);
        }
        var after=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
        if(!after.isRegularFile() || bytes.length!=attr.size() || bytes.length>FILE_LIMIT || attr.size()!=after.size()
                || !attr.lastModifiedTime().equals(after.lastModifiedTime()) || !Objects.equals(attr.fileKey(),after.fileKey()))
            throw new IOException("configuration changed while reading");
        return bytes;
    }
    private static State decodeBytes(byte[] bytes) throws IOException {
        Properties p=new Properties();
        try(Reader r=new InputStreamReader(new ByteArrayInputStream(bytes),StandardCharsets.UTF_8.newDecoder())) {p.load(r);}
        return decode(p);
    }
    private static boolean isEditable(Path path) throws IOException {
        if(!Files.isWritable(path))return false;
        var views=path.getFileSystem().supportedFileAttributeViews();
        if(views.contains("posix")){
            // Even when running as root, respect an explicitly read-only file in a writable directory.
            var perms=Files.getPosixFilePermissions(path,LinkOption.NOFOLLOW_LINKS);
            if(!perms.contains(PosixFilePermission.OWNER_WRITE) && !perms.contains(PosixFilePermission.GROUP_WRITE)
                    && !perms.contains(PosixFilePermission.OTHERS_WRITE))return false;
        }
        // Unix filesystems can expose an optional DOS emulation view which is not supported
        // on every mounted volume. Check the native DOS flag for Windows filesystems.
        if(!views.contains("posix") && views.contains("dos")
                && Files.readAttributes(path,DosFileAttributes.class,LinkOption.NOFOLLOW_LINKS).isReadOnly())return false;
        return true;
    }
    private static void protect(Path intended,State valid,String message){
        file=intended;protectedFile=true;
        if(valid==null){valid=defaults();valid.enabled=false;}
        state=valid;
        Logger.getLogger("MentalityGM").warning(message);
    }

    /** Retain malformed/unknown configurations untouched. A restart after repair re-enables editing. */
    public static synchronized void load(Path path) {
        file=Objects.requireNonNull(path).toAbsolutePath(); protectedFile=false; state=defaults();
        if(Files.notExists(file,LinkOption.NOFOLLOW_LINKS))return;
        try {
            State valid=decodeBytes(readConfig(file));
            if(!isEditable(file)){protect(file,valid,"Configuration is read-only. Settings changes are disabled.");return;}
            state=valid;
        } catch (IOException|RuntimeException e) {
            protect(file,null,"Settings file could not be loaded. Outlines and writing are disabled; your file has been preserved.");
        }
    }

    public static int color(String entityId, String nickname, String category, boolean multiplayer, String serverAddress,
                            double playerX, double playerY, double playerZ, double entityX, double entityY, double entityZ) {
        State s=state;
        return highlightRange(s,playerX,playerY,playerZ,entityX,entityY,entityZ)
                ? selectedColor(s,entityId,nickname,category,multiplayer,serverAddress) : -1;
    }
    /** Shared preset + explicit server opt-in. The caller must pass its own channel's
     * range check first. Shape highlighting never uses the HUD's larger search volume. */
    static int selectedColor(String entityId,String nickname,String category,boolean multiplayer,String serverAddress) {
        return selectedColor(state,entityId,nickname,category,multiplayer,serverAddress);
    }
    private static int selectedColor(State s,String entityId,String nickname,String category,boolean multiplayer,String serverAddress) {
        if (!s.enabled || category==null || (multiplayer && (serverAddress==null || !s.allowedServers.contains(serverKey(serverAddress)))))return -1;
        Profile p=s.current();
        Integer group=p.groups.get(category);
        if ("players".equals(category)) {
            // A type rule cannot make players visible or override the existing exact nickname behavior.
            if (nickname!=null) {
                Integer rule=p.players.get(nickname.toLowerCase(Locale.ROOT));
                if (rule!=null) return rule;
            }
        } else if (entityId!=null && (group!=null || EXACT_ENTITY_CATEGORY.equals(category))) {
            Integer rule=p.mobs.get(entityId);
            if (rule!=null) return rule;
        }
        return group==null ? -1 : group;
    }
    static boolean hasEntityTypeRules() { return !state.current().mobs.isEmpty(); }

    public static boolean showNames() { return state.showNames; }
    public static void showNames(boolean enabled) throws IOException { edit(s -> s.showNames = enabled); }
    /** Show health for eligible targets. Never enables names or changes selection. */
    public static boolean showHealthHearts() { return state.showHealthHearts; }
    public static void showHealthHearts(boolean show) throws IOException { edit(s -> s.showHealthHearts=show); }
    /** Client-only opt-in for already selected invisible mobs. Does not grant access or apply to players. */
    public static boolean showInvisibleMobs() { return state.showInvisibleMobs; }
    public static void showInvisibleMobs(boolean show) throws IOException { edit(s -> s.showInvisibleMobs = show); }
    public static boolean showInvisiblePlayers() { return state.showInvisiblePlayers; }
    public static void showInvisiblePlayers(boolean show) throws IOException { edit(s -> s.showInvisiblePlayers=show); }
    public static boolean invisibleColorEnabled() { return state.invisibleColorEnabled; }
    public static void invisibleColorEnabled(boolean value) throws IOException { edit(s -> s.invisibleColorEnabled=value); }
    public static int invisibleColor() { return state.invisibleColor; }
    public static void invisibleColor(int rgb) throws IOException { edit(s -> s.invisibleColor=validateRgb(rgb)); }
    public static boolean invisibleNameSuffix() { return state.invisibleNameSuffix; }
    public static void invisibleNameSuffix(boolean value) throws IOException { edit(s -> s.invisibleNameSuffix=value); }
    public static boolean labelRangeLinked() { return state.labelRangeLinked; }
    public static void labelRangeLinked(boolean value) throws IOException { edit(s -> s.labelRangeLinked=value); }
    public static DistanceMode labelDistanceMode() { return state.labelDistanceMode; }
    public static void labelDistanceMode(DistanceMode mode) throws IOException { edit(s -> s.labelDistanceMode=Objects.requireNonNull(mode)); }
    public static int labelDistance() { return state.labelDistance; }
    public static void labelDistance(int value) throws IOException { edit(s -> s.labelDistance=validateRange(value,MIN_LABEL_BLOCK_RADIUS,MAX_BLOCK_RADIUS)); }
    public static int labelChunkRadius() { return state.labelChunkRadius; }
    public static void labelChunkRadius(int value) throws IOException { edit(s -> s.labelChunkRadius=validateRange(value,0,MAX_CHUNK_RADIUS)); }
    private static boolean highlightRange(State s,double px,double py,double pz,double ex,double ey,double ez) {
        return SelectionRange.includes(s.distanceMode,s.distance,s.chunkRadius,px,py,pz,ex,ey,ez);
    }
    static boolean highlightIncludes(double px,double py,double pz,double ex,double ey,double ez) {
        State s=state;
        return s.enabled && highlightRange(s,px,py,pz,ex,ey,ez);
    }
    /** Linking inherits RANGE, never another channel's switch; explicit radii are not intersections. */
    private static boolean nameRange(State s,double px,double py,double pz,double ex,double ey,double ez) {
        return s.labelRangeLinked ? highlightRange(s,px,py,pz,ex,ey,ez)
                : SelectionRange.includes(s.labelDistanceMode,s.labelDistance,s.labelChunkRadius,px,py,pz,ex,ey,ez);
    }
    public static boolean labelIncludes(double px,double py,double pz,double ex,double ey,double ez) {
        State s=state;
        return s.enabled && s.showNames && nameRange(s,px,py,pz,ex,ey,ez);
    }
    public static boolean healthRangeLinked() { return state.healthRangeLinked; }
    public static void healthRangeLinked(boolean value) throws IOException { edit(s -> s.healthRangeLinked=value); }
    public static DistanceMode healthDistanceMode() { return state.healthDistanceMode; }
    public static void healthDistanceMode(DistanceMode mode) throws IOException { edit(s -> s.healthDistanceMode=Objects.requireNonNull(mode)); }
    public static int healthDistance() { return state.healthDistance; }
    public static void healthDistance(int value) throws IOException { edit(s -> s.healthDistance=validateRange(value,MIN_LABEL_BLOCK_RADIUS,MAX_BLOCK_RADIUS)); }
    public static int healthChunkRadius() { return state.healthChunkRadius; }
    public static void healthChunkRadius(int value) throws IOException { edit(s -> s.healthChunkRadius=validateRange(value,0,MAX_CHUNK_RADIUS)); }
    /** Hearts may be projected alone; linked hearts reuse the effective name range. */
    public static boolean healthIncludes(double px,double py,double pz,double ex,double ey,double ez) {
        State s=state;
        return s.enabled && s.showHealthHearts && (s.healthRangeLinked ? nameRange(s,px,py,pz,ex,ey,ez)
                : SelectionRange.includes(s.healthDistanceMode,s.healthDistance,s.healthChunkRadius,px,py,pz,ex,ey,ez));
    }
    private static int validateRange(int v,int min,int max) { if(v<min || v>max)throw invalid("distance");return v; }
    private static int validateRgb(int v) { if(v<0 || v>0xffffff)throw invalid("color");return v; }
    public static int accentColor() { return state.accentColor; }
    public static void accentColor(int value) throws IOException { edit(s -> s.accentColor=validateRgb(value)); }
    public static MenuLayout menuLayout() { return state.menuLayout; }
    public static void menuLayout(MenuLayout value) throws IOException { edit(s -> s.menuLayout=Objects.requireNonNull(value)); }
    public static boolean menuAnimations() { return state.menuAnimations; }
    public static void menuAnimations(boolean value) throws IOException { edit(s -> s.menuAnimations=value); }
    public static boolean meleeIndicator() {return state.meleeIndicator;}
    public static void meleeIndicator(boolean value) throws IOException { edit(s->s.meleeIndicator=value); }
    public static int meleeColor() {return state.meleeColor;}
    public static void meleeColor(int value) throws IOException { edit(s->s.meleeColor=validateRgb(value)); }
    public static boolean projectileEnabled(Projectile kind) {return state.projectiles.contains(Objects.requireNonNull(kind));}
    public static boolean anyProjectileEnabled() {return !state.projectiles.isEmpty();}
    public static int projectileCount() {return state.projectiles.size();}
    public static void projectileEnabled(Projectile kind,boolean value) throws IOException {
        Objects.requireNonNull(kind);edit(s->{if(value)s.projectiles.add(kind);else s.projectiles.remove(kind);});
    }
    public static boolean bowIndicator() {return projectileEnabled(Projectile.BOW);}
    public static void bowIndicator(boolean value) throws IOException {projectileEnabled(Projectile.BOW,value);}
    public static int bowColor() {return state.bowColor;}
    public static void bowColor(int value) throws IOException { edit(s->s.bowColor=validateRgb(value)); }
    public static boolean enabled() { return state.enabled; }
    public static DisplayMode displayMode() { return state.displayMode; }
    private static String serverKey(String endpoint) { return endpoint.strip().toLowerCase(Locale.ROOT); }
    public static boolean serverAllowed(String address) { return address!=null && state.allowedServers.contains(serverKey(address)); }
    private static String checkedServerKey(String raw) {
        if(raw==null) throw invalid("key");
        String key=serverKey(raw);
        if(key.isEmpty() || key.length()>255 || key.codePoints().anyMatch(c->Character.isWhitespace(c) || Character.isISOControl(c)
                || Character.getType(c)==Character.FORMAT || c=='/' || c=='@' || c==92)) throw invalid("key");
        return key;
    }
    public static DistanceMode distanceMode() { return state.distanceMode; }
    public static int distance() { return state.distance; }
    public static int chunkRadius() { return state.chunkRadius; }
    public static boolean readOnly() { return protectedFile; }
    public static int active() { return state.active; }
    public static String activeName() { return state.current().name; }
    public static List<String> names() { return state.profiles.stream().map(p->p.name).toList(); }
    public static Set<String> keys(Kind k) { return Set.copyOf(state.current().map(k).keySet()); }
    public static Integer rule(Kind k,String key) { return state.current().map(k).get(normalizeKey(k,key)); }

    static String normalizedName(String name) {
        if(name==null) throw invalid("name");
        String v=Normalizer.normalize(name.strip(), Normalizer.Form.NFC);
        if(v.isEmpty()||v.codePointCount(0,v.length())>32||v.codePoints().anyMatch(cp->Character.isISOControl(cp)||Character.getType(cp)==Character.FORMAT||cp==0xA7))
            throw invalid("name");
        return v;
    }
    static String normalizeKey(Kind k,String raw) {
        if(raw==null) throw invalid("key");
        String key=raw.strip().toLowerCase(Locale.ROOT);
        if (!(switch(k) {
            case PLAYER -> key.matches("[a-z0-9_]{1,16}");
            case MOB -> key.length()<=256 && key.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
            case GROUP -> GROUPS.contains(key);
        })) throw invalid("key");
        return key;
    }
    private static void ensureUnique(State s,String name,int except) {
        for(int i=0;i<s.profiles.size();i++) if(i!=except && s.profiles.get(i).name.equalsIgnoreCase(name)) throw invalid("duplicate");
    }
    private static IllegalArgumentException invalid(String reason) { return new IllegalArgumentException(reason); }
    private static synchronized void edit(Consumer<State> fn) throws IOException {
        if(file==null || protectedFile) throw new IOException("readonly");
        State next=state.copy(); fn.accept(next); write(next); state=next;
    }
    public static void enabled(boolean value) throws IOException { edit(s->s.enabled=value); }
    public static void displayMode(DisplayMode mode) throws IOException { edit(s->s.displayMode=Objects.requireNonNull(mode)); }
    public static void allowServer(String address,boolean allow) throws IOException {
        String key=checkedServerKey(address);
        edit(s->{if(allow){if(s.allowedServers.size()>=256 && !s.allowedServers.contains(key))throw invalid("limit"); s.allowedServers.add(key);}
                 else s.allowedServers.remove(key);});
    }
    public static void distanceMode(DistanceMode mode) throws IOException { edit(s->s.distanceMode=Objects.requireNonNull(mode)); }
    public static void distance(int value) throws IOException { edit(s->{ if(value<MIN_BLOCK_RADIUS||value>MAX_BLOCK_RADIUS) throw invalid("distance"); s.distance=value; }); }
    public static void chunkRadius(int value) throws IOException { edit(s->{ if(value<0||value>MAX_CHUNK_RADIUS) throw invalid("distance"); s.chunkRadius=value; }); }
    public static void select(int idx) throws IOException { edit(s->{s.profiles.get(idx);s.active=idx;}); }
    /** Start with every category hidden; individual species or nicknames may opt in. */
    public static void createEmpty(String name) throws IOException {
        edit(s->{ if(s.profiles.size()>=MAX_PROFILES) throw invalid("limit"); String v=normalizedName(name); ensureUnique(s,v,-1);
            Profile n=new Profile(v); for(String group:GROUPS) n.groups.put(group,-1); s.profiles.add(n);s.active=s.profiles.size()-1; });
    }
    public static void duplicate(String name) throws IOException {
        edit(s->{ if(s.profiles.size()>=MAX_PROFILES) throw invalid("limit"); String v=normalizedName(name); ensureUnique(s,v,-1);
            Profile n=s.current().copy(); n.name=v;n.localizedTextureTitle=false; s.profiles.add(n); s.active=s.profiles.size()-1; });
    }
    public static void rename(String name) throws IOException {
        edit(s->{ String v=normalizedName(name); ensureUnique(s,v,s.active); s.current().name=v;s.current().localizedTextureTitle=false; });
    }
    public static void delete() throws IOException {
        edit(s->{if(s.profiles.size()==1) throw invalid("last"); s.profiles.remove(s.active); s.active=Math.min(s.active,s.profiles.size()-1); });
    }
    public static void rule(Kind k,String key,Integer color) throws IOException {
        final String id=normalizeKey(k,key);
        edit(s->{ Map<String,Integer> map=s.current().map(k);
            if(k==Kind.GROUP)s.current().textureGroups.remove(id);
            if(color==null) { if(k==Kind.GROUP) throw invalid("color"); map.remove(id); }
            else { if(color< -1||color>0xFFFFFF) throw invalid("color");
                if(!map.containsKey(id) && map.size()>=MAX_RULES) throw invalid("limit"); map.put(id,color); }
        });
    }

    private static String value(Integer n) { return n<0?"off":String.format(Locale.ROOT,"%06X",n); }
    private static int parse(String v) {
        if("off".equals(v)) return -1;
        if(v==null || !v.matches("[0-9a-fA-F]{6}")) throw invalid("color");
        return Integer.parseInt(v,16);
    }
    public static int parseInputColor(String input) {
        String v=input==null?"":input.strip(); if(v.startsWith("#")) v=v.substring(1);
        if(!v.matches("[0-9a-fA-F]{6}")) throw invalid("color"); return Integer.parseInt(v,16);
    }
    private static int bounded(Properties p,String key,int min,int max) {
        int n=Integer.parseInt(Objects.requireNonNull(p.getProperty(key))); if(n<min||n>max) throw invalid(key); return n;
    }
    private static boolean bool(Properties p,String key) {
        String v=p.getProperty(key); if("true".equals(v)) return true; if("false".equals(v)) return false; throw invalid(key);
    }
    private static State decode(Properties properties) {
        if(!"1".equals(properties.getProperty("format"))) throw invalid("format");
        State s=new State(); int count=bounded(properties,"profiles",1,MAX_PROFILES);
        s.active=bounded(properties,"active",0,count-1); s.enabled=bool(properties,"enabled");
        int servers=bounded(properties,"servers",0,256);
        for(int i=0;i<servers;i++) if(!s.allowedServers.add(checkedServerKey(properties.getProperty("server."+i)))) throw invalid("key");
        // Original format-1 configurations predate the optional displayMode key.
        if (properties.containsKey("showNames")) s.showNames=bool(properties,"showNames");
        if (properties.containsKey("showHealthHearts")) s.showHealthHearts=bool(properties,"showHealthHearts");
        if (properties.containsKey("showInvisibleMobs")) s.showInvisibleMobs=bool(properties,"showInvisibleMobs");
        if(properties.containsKey("showInvisiblePlayers"))s.showInvisiblePlayers=bool(properties,"showInvisiblePlayers");
        if(properties.containsKey("invisibleColorEnabled"))s.invisibleColorEnabled=bool(properties,"invisibleColorEnabled");
        if(properties.containsKey("invisibleNameSuffix"))s.invisibleNameSuffix=bool(properties,"invisibleNameSuffix");
        if(properties.containsKey("invisibleColor"))s.invisibleColor=validateRgb(parse(properties.getProperty("invisibleColor")));
        s.displayMode=DisplayMode.valueOf(properties.getProperty("displayMode","AUTO"));
        if(properties.containsKey("labelRangeLinked"))s.labelRangeLinked=bool(properties,"labelRangeLinked");
        s.labelDistanceMode=DistanceMode.valueOf(properties.getProperty("labelDistanceMode","BLOCKS"));
        if(properties.containsKey("labelDistance"))s.labelDistance=bounded(properties,"labelDistance",MIN_LABEL_BLOCK_RADIUS,MAX_BLOCK_RADIUS);
        if(properties.containsKey("labelChunkRadius"))s.labelChunkRadius=bounded(properties,"labelChunkRadius",0,MAX_CHUNK_RADIUS);
        if(properties.containsKey("healthRangeLinked"))s.healthRangeLinked=bool(properties,"healthRangeLinked");
        s.healthDistanceMode=DistanceMode.valueOf(properties.getProperty("healthDistanceMode","BLOCKS"));
        if(properties.containsKey("healthDistance"))s.healthDistance=bounded(properties,"healthDistance",MIN_LABEL_BLOCK_RADIUS,MAX_BLOCK_RADIUS);
        if(properties.containsKey("healthChunkRadius"))s.healthChunkRadius=bounded(properties,"healthChunkRadius",0,MAX_CHUNK_RADIUS);
        if(properties.containsKey("menuAnimations"))s.menuAnimations=bool(properties,"menuAnimations");
        s.menuLayout=MenuLayout.valueOf(properties.getProperty("menuLayout","AUTO"));
        if(properties.containsKey("accentColor"))s.accentColor=validateRgb(parse(properties.getProperty("accentColor")));
        if(properties.containsKey("meleeIndicator"))s.meleeIndicator=bool(properties,"meleeIndicator");
        if(properties.containsKey("meleeColor"))s.meleeColor=validateRgb(parse(properties.getProperty("meleeColor")));
        for(Projectile kind:Projectile.values()){
            String key=kind.configKey();
            if(properties.containsKey(key)&&bool(properties,key))s.projectiles.add(kind);
        }
        if(properties.containsKey("bowColor"))s.bowColor=validateRgb(parse(properties.getProperty("bowColor")));
        s.distance=bounded(properties,"distance",MIN_BLOCK_RADIUS,MAX_BLOCK_RADIUS);
        s.distanceMode=DistanceMode.valueOf(properties.getProperty("distanceMode","BLOCKS"));
        if (properties.containsKey("chunkRadius")) s.chunkRadius=bounded(properties,"chunkRadius",0,MAX_CHUNK_RADIUS);
        // Older formats have at most 32 profiles. Preserve indices/selection; do not write during migration.
        boolean hasTextureSchema=properties.containsKey("textureColorsRevision");
        if(hasTextureSchema&&!"1".equals(properties.getProperty("textureColorsRevision")))throw invalid("format");
        if(!hasTextureSchema&&count>=MAX_PROFILES)throw invalid("profiles");
        for(int i=0;i<count;i++) {
            String prefix="p."+i+"."; String name=normalizedName(properties.getProperty(prefix+"name")); ensureUnique(s,name,-1);
            Profile p=new Profile(name);
            for (String g:GROUPS) p.groups.put(g,parse(properties.getProperty(prefix+"group."+g)));
            if(hasTextureSchema){
                String modes=properties.getProperty("textureGroups."+i,"");
                if(!modes.isEmpty())for(String g:modes.split(",",-1)){
                    if(!MOB_GROUPS.contains(g)||p.groups.get(g)<0||!p.textureGroups.add(g))throw invalid("key");
                }
                if(properties.containsKey("textureTitle."+i)){
                    p.localizedTextureTitle=bool(properties,"textureTitle."+i);
                    if(p.localizedTextureTitle&&!p.name.startsWith(TEXTURE_TEMPLATE))throw invalid("name");
                }
            }
            s.profiles.add(p);
        }
        for(String prop:properties.stringPropertyNames()) {
            if(!prop.startsWith("p.")) continue;
            String[] part=prop.split("\\.",4);
            if(part.length<3) throw invalid("key");
            int idx=Integer.parseInt(part[1]); if(idx<0||idx>=count) throw invalid("key");
            if(part.length==3 && part[2].equals("name")) continue;
            if(part.length!=4) throw invalid("key");
            Kind k=switch(part[2]) {case "group" -> Kind.GROUP; case "mob" -> Kind.MOB; case "player" -> Kind.PLAYER; default -> throw invalid("key");};
            Map<String,Integer> map=s.profiles.get(idx).map(k); String id=normalizeKey(k,part[3]);
            if(!id.equals(part[3]) || (map.size()>=MAX_RULES && !map.containsKey(id))) throw invalid("limit");
            map.put(id,parse(properties.getProperty(prop)));
        }
        if(!hasTextureSchema)addTextureTemplate(s);
        return s;
    }
    private static void write(State s) throws IOException {
        Properties p=new Properties(); p.setProperty("format","1"); p.setProperty("active",""+s.active);
        p.setProperty("profiles",""+s.profiles.size()); p.setProperty("enabled",""+s.enabled);
        p.setProperty("servers",""+s.allowedServers.size());int a=0;
        for(String server:s.allowedServers) p.setProperty("server."+a++,server);
        p.setProperty("distance",""+s.distance);
        p.setProperty("distanceMode",s.distanceMode.name());
        p.setProperty("chunkRadius",""+s.chunkRadius);
        p.setProperty("displayMode",s.displayMode.name());
        p.setProperty("showNames",Boolean.toString(s.showNames));
        p.setProperty("showHealthHearts",Boolean.toString(s.showHealthHearts));
        p.setProperty("showInvisibleMobs",Boolean.toString(s.showInvisibleMobs));
        p.setProperty("showInvisiblePlayers",Boolean.toString(s.showInvisiblePlayers));
        p.setProperty("invisibleColorEnabled",Boolean.toString(s.invisibleColorEnabled));
        p.setProperty("invisibleColor",value(s.invisibleColor));
        p.setProperty("invisibleNameSuffix",Boolean.toString(s.invisibleNameSuffix));
        p.setProperty("labelRangeLinked",Boolean.toString(s.labelRangeLinked));
        p.setProperty("labelDistanceMode",s.labelDistanceMode.name());
        p.setProperty("labelDistance",Integer.toString(s.labelDistance));
        p.setProperty("labelChunkRadius",Integer.toString(s.labelChunkRadius));
        p.setProperty("healthRangeLinked",Boolean.toString(s.healthRangeLinked));
        p.setProperty("healthDistanceMode",s.healthDistanceMode.name());
        p.setProperty("healthDistance",Integer.toString(s.healthDistance));
        p.setProperty("healthChunkRadius",Integer.toString(s.healthChunkRadius));
        p.setProperty("menuAnimations",Boolean.toString(s.menuAnimations));
        p.setProperty("menuLayout",s.menuLayout.name());
        p.setProperty("accentColor",value(s.accentColor));
        p.setProperty("meleeIndicator",Boolean.toString(s.meleeIndicator));
        p.setProperty("meleeColor",value(s.meleeColor));
        for(Projectile kind:Projectile.values())p.setProperty(kind.configKey(),Boolean.toString(s.projectiles.contains(kind)));
        p.setProperty("bowColor",value(s.bowColor));
        p.setProperty("textureColorsRevision","1");
        for(int i=0;i<s.profiles.size();i++) {
            Profile profile=s.profiles.get(i);
            if(!profile.textureGroups.isEmpty())p.setProperty("textureGroups."+i,String.join(",",profile.textureGroups));
            if(profile.localizedTextureTitle)p.setProperty("textureTitle."+i,"true");
            String pre="p."+i+"."; Profile q=s.profiles.get(i); p.setProperty(pre+"name",q.name);
            q.groups.forEach((k,v)->p.setProperty(pre+"group."+k,value(v)));
            q.players.forEach((k,v)->p.setProperty(pre+"player."+k,value(v)));
            q.mobs.forEach((k,v)->p.setProperty(pre+"mob."+k,value(v)));
        }
        Path dir=file.getParent(); Files.createDirectories(dir); Path temp=Files.createTempFile(dir,"mentalitygm-", ".tmp");
        try {
            try(Writer w=Files.newBufferedWriter(temp,StandardCharsets.UTF_8)) {p.store(w,"MentalityGM / format 1");}
            if(Files.size(temp)>FILE_LIMIT) throw new IOException("configuration too large");
            Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(temp);}
    }
}
