package de.danoeh.antennapod.smartplay.serviceinterface;

public abstract class DeviceSpeed {
    private static DeviceSpeed instance = new DeviceSpeedStub();

    public static DeviceSpeed getInstance() {
        return instance;
    }

    public static void setInstance(DeviceSpeed instance) {
        DeviceSpeed.instance = instance;
    }

    public interface SpeedSetter {
        void setSpeed(float speed);
    }

    public abstract float onSpeedSet(float baseSpeed, SpeedSetter setter);
}
