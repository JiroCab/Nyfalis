package olupis.world.interfaces;

import arc.struct.*;
import olupis.world.blocks.turret.TurretModes.*;

public interface TurretModeable{
    default Seq<TurretMode> modes(){
        return new Seq<>();
    }

}
