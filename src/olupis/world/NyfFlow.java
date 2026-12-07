package olupis.world;

import arc.*;
import arc.graphics.*;
import arc.graphics.gl.*;
import arc.math.*;
import arc.struct.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.*;
import olupis.world.blocks.environment.*;

import static mindustry.Vars.*;

/** Directional water flow. Maps store flow paths (polylines drawn in the map editor) in their rules tags
 * (key {@link #tag}). On load they are turned into a per tile flow field (direction, strength, speed), which
 * also picks up every {@link FlowWaterTile}. The field is uploaded as a small texture that the water shader
 * (assets/shaders/nyfflowwater.frag) uses to make the water visibly stream along the paths.
 * Optionally the current also pushes ground and naval units. */
public class NyfFlow{
    /** rules tag holding the map's flow paths */
    public static final String tag = "nyf-flow";
    /** player setting, lets people turn the flowing water shader off */
    public static final String setting = "nyfalis-water-flow";

    /** current map's paths */
    public static FlowData data = new FlowData();

    /** per tile field, index = tile.array() */
    public static int fw, fh;
    public static float[] fx = {}, fy = {}, fs = {}, fspd = {};
    /** whether any tile has flow */
    public static boolean any;

    static @Nullable Texture texture;
    static boolean dirty;
    static @Nullable FlowShader shader;
    static boolean failed;

    /** Reads the paths of the map being played/edited and rebuilds the field. */
    public static void load(){
        String raw = state.rules.tags.get(tag);
        data = raw == null ? new FlowData() : FlowData.read(raw);
        build(data);
    }

    /** Rebuilds the field from the given paths and the flow water tiles of the current world. */
    public static void build(FlowData d){
        int w = world.width(), h = world.height(), n = w * h;
        fw = w;
        fh = h;
        if(fx.length != n){
            fx = new float[n];
            fy = new float[n];
            fs = new float[n];
            fspd = new float[n];
        }
        float[] vx = new float[n], vy = new float[n], ws = new float[n], str = new float[n], spd = new float[n];

        for(FlowPath path : d.paths){
            int count = path.points.size / 2;
            if(count < 2) continue;
            float W = Math.max(path.width, 0.5f);
            float[] p = path.points.items;
            for(int i = 0; i < count - 1; i++){
                float ax = p[i * 2], ay = p[i * 2 + 1], bx = p[i * 2 + 2], by = p[i * 2 + 3];
                float dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy;
                if(len2 < 0.0001f) continue;
                float len = Mathf.sqrt(len2), ux = dx / len, uy = dy / len;
                int minx = Math.max((int)Math.floor(Math.min(ax, bx) - W), 0), maxx = Math.min((int)Math.ceil(Math.max(ax, bx) + W), w - 1);
                int miny = Math.max((int)Math.floor(Math.min(ay, by) - W), 0), maxy = Math.min((int)Math.ceil(Math.max(ay, by) + W), h - 1);
                for(int y = miny; y <= maxy; y++){
                    for(int x = minx; x <= maxx; x++){
                        float t = Mathf.clamp(((x - ax) * dx + (y - ay) * dy) / len2);
                        float cx = ax + dx * t - x, cy = ay + dy * t - y;
                        float dst = Mathf.sqrt(cx * cx + cy * cy);
                        if(dst > W) continue;
                        float k = dst / W;
                        float wgt = (1f - k) * (1f - k) + 0.0001f;
                        int idx = y * w + x;
                        vx[idx] += ux * wgt;
                        vy[idx] += uy * wgt;
                        ws[idx] += wgt;
                        spd[idx] += path.speed * wgt;
                        str[idx] = Math.max(str[idx], 1f - Mathf.curve(k, 0.65f, 1f));
                    }
                }
            }
        }

        //placed flow water tiles count too, with their own direction
        for(int i = 0; i < n; i++){
            Tile tile = world.tiles.geti(i);
            if(tile.floor() instanceof FlowWaterTile){
                float a = tile.extraData;
                vx[i] += Mathf.cosDeg(a) * 2f;
                vy[i] += Mathf.sinDeg(a) * 2f;
                ws[i] += 2f;
                spd[i] += FlowWaterTile.flowSpeed * 2f;
                str[i] = 1f;
            }
        }

        //soften the field a little so bends and joins are smooth
        any = false;
        for(int y = 0; y < h; y++){
            for(int x = 0; x < w; x++){
                float sx = 0, sy = 0, sw = 0, ss = 0, sp = 0;
                for(int oy = -1; oy <= 1; oy++){
                    for(int ox = -1; ox <= 1; ox++){
                        int nx = x + ox, ny = y + oy;
                        if(nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                        int j = ny * w + nx;
                        float k = ox == 0 && oy == 0 ? 2f : 1f;
                        sx += vx[j] * k;
                        sy += vy[j] * k;
                        sw += ws[j] * k;
                        sp += spd[j] * k;
                        ss += str[j] * k;
                    }
                }
                int i = y * w + x;
                float len = Mathf.sqrt(sx * sx + sy * sy);
                if(sw <= 0.00001f || len < 0.00001f){
                    fx[i] = fy[i] = fs[i] = fspd[i] = 0f;
                    continue;
                }
                fx[i] = sx / len;
                fy[i] = sy / len;
                fspd[i] = Mathf.clamp(sp / sw);
                //strength only where it is actually covered, and only on liquid floors
                float s = Math.min(str[i], ss / 10f * 1.6f);
                Floor floor = world.tiles.geti(i).floor();
                fs[i] = floor.isLiquid ? Mathf.clamp(s) : 0f;
                if(fs[i] > 0.01f) any = true;
            }
        }
        dirty = true;
        updateShader();
    }

    public static boolean has(int x, int y){
        return x >= 0 && y >= 0 && x < fw && y < fh && fs[y * fw + x] > 0.01f;
    }

    /** The water shader only takes over when the map actually has flowing water. */
    public static void updateShader(){
        if(headless || !(CacheLayer.water instanceof CacheLayer.ShaderLayer layer)) return;
        boolean on = any && !failed && Core.settings.getBool(setting, true) && ensureShader();
        Shader want = on ? shader : Shaders.water;
        if(layer.shader != want) layer.shader = want;
    }

    static boolean ensureShader(){
        if(shader != null) return true;
        try{
            shader = new FlowShader();
            return true;
        }catch(Throwable e){
            Log.err("[Nyfalis] Flowing water shader failed to compile, water flow visuals are off", e);
            failed = true;
            return false;
        }
    }

    static Texture texture(){
        if(texture == null || dirty || texture.width != fw || texture.height != fh){
            dirty = false;
            Pixmap pix = new Pixmap(Math.max(fw, 1), Math.max(fh, 1));
            for(int y = 0; y < fh; y++){
                for(int x = 0; x < fw; x++){
                    int i = y * fw + x;
                    pix.set(x, y, Color.rgba8888(fx[i] * 0.5f + 0.5f, fy[i] * 0.5f + 0.5f, fs[i], fspd[i]));
                }
            }
            if(texture != null && texture.width == fw && texture.height == fh){
                texture.draw(pix);
            }else{
                if(texture != null) texture.dispose();
                texture = new Texture(pix);
                texture.setFilter(Texture.TextureFilter.linear);
                texture.setWrap(Texture.TextureWrap.clampToEdge);
            }
            pix.dispose();
        }
        return texture;
    }

    /** Current pushing units along. Runs on server and clients alike. */
    public static void update(){
        if(!state.isGame() || state.isPaused() || !any || data.push <= 0f) return;
        float base = data.push * 0.55f * Time.delta;
        Groups.unit.each(u -> {
            if(u.isFlying() || u.type.hovering) return;
            Tile t = u.tileOn();
            if(t == null || !t.floor().isLiquid) return;
            int i = t.array();
            if(i >= fs.length) return;
            float s = fs[i];
            if(s <= 0.01f) return;
            float amt = base * s * (0.35f + fspd[i]);
            u.move(fx[i] * amt, fy[i] * amt);
        });
    }

    /** The vanilla water look plus a flow map, see assets/shaders/nyfflowwater.frag. */
    public static class FlowShader extends Shader{
        public FlowShader(){
            super(tree.get("shaders/screenspace.vert"), tree.get("shaders/nyfflowwater.frag"));
        }

        @Override
        public void apply(){
            setUniformf("u_campos", Core.camera.position.x - Core.camera.width / 2, Core.camera.position.y - Core.camera.height / 2);
            setUniformf("u_resolution", Core.camera.width, Core.camera.height);
            setUniformf("u_time", olupis.world.weather.NyfWeather.flowTime);
            setUniformf("u_flowsize", Math.max(fw, 1), Math.max(fh, 1));
            texture().bind(1);
            renderer.effectBuffer.getTexture().bind(0);
            setUniformi("u_flow", 1);
        }
    }

    public static class FlowPath{
        /** half width in tiles, how far the flow reaches from the line */
        public float width = 8f;
        /** 0..1 */
        public float speed = 0.5f;
        /** x0, y0, x1, y1... in tile coordinates (tile centres are whole numbers) */
        public FloatSeq points = new FloatSeq();

        public FlowPath copy(){
            FlowPath p = new FlowPath();
            p.width = width;
            p.speed = speed;
            p.points.addAll(points);
            return p;
        }

        public int count(){
            return points.size / 2;
        }

        public float x(int i){
            return points.get(i * 2);
        }

        public float y(int i){
            return points.get(i * 2 + 1);
        }
    }

    /** Stored as "1;push|width,speed,x,y,x,y...|..." to keep map files small. */
    public static class FlowData{
        /** how hard the current pushes units, 0 = only visual */
        public float push = 0f;
        public Seq<FlowPath> paths = new Seq<>();

        public boolean isEmpty(){
            return paths.isEmpty() && push <= 0f;
        }

        public FlowData copy(){
            FlowData d = new FlowData();
            d.push = push;
            for(FlowPath p : paths) d.paths.add(p.copy());
            return d;
        }

        public String write(){
            StringBuilder b = new StringBuilder("1;").append(f(push));
            for(FlowPath p : paths){
                if(p.count() < 1) continue;
                b.append('|').append(f(p.width)).append(',').append(f(p.speed));
                for(int i = 0; i < p.points.size; i++) b.append(',').append(f(p.points.get(i)));
            }
            return b.toString();
        }

        static String f(float v){
            return Strings.autoFixed(v, 2);
        }

        public static FlowData read(String raw){
            FlowData d = new FlowData();
            try{
                String[] parts = raw.split("\\|");
                String[] head = parts[0].split(";");
                if(head.length > 1) d.push = Strings.parseFloat(head[1], 0f);
                for(int i = 1; i < parts.length; i++){
                    String[] v = parts[i].split(",");
                    if(v.length < 4) continue;
                    FlowPath p = new FlowPath();
                    p.width = Strings.parseFloat(v[0], 6f);
                    p.speed = Strings.parseFloat(v[1], 0.5f);
                    for(int j = 2; j + 1 < v.length; j += 2){
                        p.points.add(Strings.parseFloat(v[j], 0f), Strings.parseFloat(v[j + 1], 0f));
                    }
                    d.paths.add(p);
                }
            }catch(Throwable e){
                Log.err("[Nyfalis] Bad water flow data in map", e);
            }
            return d;
        }
    }
}
