package olupis.world.interfaces;

import arc.struct.*;
import arc.util.*;
import mindustry.gen.*;
import olupis.world.blocks.turret.*;
import olupis.world.blocks.turret.TurretModes.*;

public interface TurretModeable{
    default Seq<TurretMode> modes(){
        return new Seq<>();
    }

    default @Nullable TurretMode  findMode(Object value){
        if(value == null) return null;
        if(value instanceof TurretMode a) return a;
        if(value instanceof String s){ return modes().find(b-> b.name.equals(s)); }
        return null;
    }

    default void setMode(Building build, TurretMode mode){

    }
}
