package olupis.world.weather;

import arc.util.io.*;
import mindustry.net.*;

/** Server to clients, twice a second: the active Nyfalis storms. */
public class NyfWeatherSyncPacket extends Packet{
    private byte[] DATA = NODATA;

    @Override
    public void write(Writes write){
        NyfWeather.writeStorms(write);
    }

    @Override
    public void read(Reads read, int length){
        DATA = read.b(length);
    }

    @Override
    public void handleClient(){
        BAIS.setBytes(DATA);
        NyfWeather.readStorms(READ, true);
    }
}
