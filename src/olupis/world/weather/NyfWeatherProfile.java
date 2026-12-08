package olupis.world.weather;

import arc.struct.*;
import arc.util.*;

/** What weather a map gets. Stored in the map's rules tags (key {@link NyfWeather#tag}) as
 * "1;style;calm;mist;lightning|type,chance,min,max|...". */
public class NyfWeatherProfile{
    public static final int steady = 0, changing = 1, stormy = 2;
    public static final String[] styleNames = {"steady", "changing", "stormy"};

    /** how much strength drifts and how often storms grow over the whole map */
    public int style = changing;
    /** 0 = weather almost always, 1 = long clear spells */
    public float calm = 0.5f;
    /** heavy rain leaves mist behind */
    public boolean mistAfterRain = true;
    /** downpours bring lightning and thunder */
    public boolean lightning = true;
    public Seq<Entry> entries = new Seq<>();

    public static class Entry{
        public NyfWeatherType type;
        /** relative chance of this weather being picked */
        public float chance = 1f;
        /** strength range, 0..1 */
        public float min = 0.15f, max = 0.9f;

        public Entry(NyfWeatherType type, float chance, float min, float max){
            this.type = type;
            this.chance = chance;
            this.min = min;
            this.max = max;
        }

        public Entry copy(){
            return new Entry(type, chance, min, max);
        }
    }

    public boolean isEmpty(){
        return entries.isEmpty();
    }

    public @Nullable Entry get(NyfWeatherType type){
        return entries.find(e -> e.type == type);
    }

    public NyfWeatherProfile add(NyfWeatherType type, float chance, float min, float max){
        entries.remove(e -> e.type == type);
        entries.add(new Entry(type, chance, min, max));
        return this;
    }

    public NyfWeatherProfile copy(){
        NyfWeatherProfile p = new NyfWeatherProfile();
        p.style = style;
        p.calm = calm;
        p.mistAfterRain = mistAfterRain;
        p.lightning = lightning;
        for(Entry e : entries) p.entries.add(e.copy());
        return p;
    }

    public String write(){
        StringBuilder b = new StringBuilder("1;").append(style).append(';').append(f(calm)).append(';').append(mistAfterRain ? 1 : 0).append(';').append(lightning ? 1 : 0);
        for(Entry e : entries){
            b.append('|').append(e.type.name).append(',').append(f(e.chance)).append(',').append(f(e.min)).append(',').append(f(e.max));
        }
        return b.toString();
    }

    static String f(float v){
        return Strings.autoFixed(v, 2);
    }

    public static NyfWeatherProfile read(String raw){
        NyfWeatherProfile p = new NyfWeatherProfile();
        try{
            String[] parts = raw.split("\\|");
            String[] head = parts[0].split(";");
            if(head.length > 1) p.style = Math.max(0, Math.min(2, Strings.parseInt(head[1], changing)));
            if(head.length > 2) p.calm = Strings.parseFloat(head[2], 0.5f);
            if(head.length > 3) p.mistAfterRain = !head[3].equals("0");
            if(head.length > 4) p.lightning = !head[4].equals("0");
            for(int i = 1; i < parts.length; i++){
                String[] v = parts[i].split(",");
                NyfWeatherType type = NyfWeatherType.get(v[0]);
                if(type == null || v.length < 4) continue;
                p.add(type, Strings.parseFloat(v[1], 1f), Strings.parseFloat(v[2], 0.15f), Strings.parseFloat(v[3], 0.9f));
            }
        }catch(Throwable e){
            Log.err("[Nyfalis] Bad weather profile in map", e);
        }
        return p;
    }
}
