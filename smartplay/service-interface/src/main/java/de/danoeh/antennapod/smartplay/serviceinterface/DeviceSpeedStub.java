package de.danoeh.antennapod.smartplay.serviceinterface;

public class DeviceSpeedStub extends DeviceSpeed {
    @Override
    public float onSpeedSet(float baseSpeed, SpeedSetter setter) {
        return baseSpeed;
    }
}
